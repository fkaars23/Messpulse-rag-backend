# MessPulse RAG backend

**Farhan Ali** · Roll no. 23051747

A Retrieval-Augmented Generation service in Java 17 / Spring Boot 3.5. It ingests documents
(PDF, Word, HTML, Markdown, plain text), chunks and embeds them into a vector store, and answers
questions with Claude using only the retrieved passages, citing them by number.

It runs fully offline by default (deterministic hashing embeddings, in-memory store, stub LLM) so
the pipeline can be exercised before any API key exists. Real providers are a configuration change.

## How it works

Every stage is an interface with at least two implementations. The two pipelines map onto the
packages like this:

### Ingestion pipeline (offline) — `POST /api/documents`

| Step | Class | What it does |
|------|-------|--------------|
| 1. Parse | `ingestion.DocumentParser` | Apache Tika detects the file type from its bytes, runs the matching parser (PDFBox, POI, HTML, ...) and returns clean body text. Whitespace is normalised so paragraph breaks are consistent. |
| 2. Chunk | `ingestion.RecursiveTextChunker` | Splits on paragraph → line → sentence → word → character boundaries, packing pieces into chunks of at most `rag.chunking.size` characters (default 500) with `rag.chunking.overlap` characters (default 50) shared between neighbours. |
| 3. Embed | `embedding.EmbeddingModel` | Sends chunks in batches to `OpenAiEmbeddingModel` (`text-embedding-3-small`), `VoyageEmbeddingModel` (`voyage-3.5`), or the offline `HashingEmbeddingModel`. Each returns one `float[]` per chunk. |
| 4. Store | `store.VectorStore` | `PgVectorStore` writes to Postgres + pgvector with an HNSW cosine index; `InMemoryVectorStore` keeps everything in a map for dev and tests. |

`ingestion.IngestionService` runs the four steps. A document's id is a hash of its text, so
ingesting the same content twice replaces the earlier copy instead of duplicating it.

### Retrieval & generation pipeline (online) — `POST /api/query`

| Step | Class | What it does |
|------|-------|--------------|
| 1. Embed the question | `retrieval.Retriever` | Uses the *same* embedding model as ingestion, so query and chunks live in one vector space. |
| 2. Similarity search | `store.VectorStore` | Returns the `topK` chunks with the highest cosine similarity (pgvector's `<=>` operator, or a brute-force scan in memory). |
| 3. Build the prompt | `generation.PromptBuilder` | A fixed system prompt carries the rules (answer only from the documents, cite `[n]`, admit gaps). The user turn wraps each chunk in a numbered `<document>` block followed by the question. |
| 4. Generate | `generation.ChatModel` | `AnthropicChatModel` makes one Messages API call to `claude-opus-5` through the official SDK; `StubChatModel` echoes the prompt back for offline runs. |

`generation.RagService` runs these steps. If retrieval returns nothing, the LLM is skipped and the
response says so (`grounded: false`) — there is nothing to ground an answer in, and calling the
model would only invite a confident guess.

## Quick start (no API keys)

Requires a JDK 17 or newer on `PATH` (or `JAVA_HOME`). The Maven wrapper downloads Maven itself.

```bash
cd rag-backend
./mvnw test                 # 36 tests: chunker, embeddings, stores, parser (incl. a real PDF), HTTP API
./mvnw spring-boot:run      # http://localhost:8080
```

On Windows use `mvnw.cmd` instead of `./mvnw`.

Then, in another terminal:

```bash
# Ingest a file (anything Tika can read)
curl -F "file=@../README.md" http://localhost:8080/api/documents

# Ingest text that is already clean
curl -H "Content-Type: application/json" \
     -d '{"name":"mess-timings","text":"Dinner is served from 7:30 PM to 9:30 PM. On Sundays it starts an hour later."}' \
     http://localhost:8080/api/documents/text

# See what retrieval finds (no LLM involved)
curl "http://localhost:8080/api/search?q=when%20is%20dinner&k=3"

# Ask a question. With the stub LLM the answer is the grounded prompt itself.
curl -H "Content-Type: application/json" \
     -d '{"question":"When is dinner served on Sundays?"}' \
     http://localhost:8080/api/query
```

## Switching to real providers

Set environment variables (or edit `src/main/resources/application.yml`) and restart.

| Variable | Values | Default |
|----------|--------|---------|
| `RAG_EMBEDDING_PROVIDER` | `hashing`, `openai`, `voyage` | `hashing` |
| `RAG_EMBEDDING_MODEL` | provider model id | `text-embedding-3-small` |
| `RAG_EMBEDDING_DIMENSIONS` | vector width; must match the model (1536 for `text-embedding-3-small`, 1024 for `voyage-3.5`) | `1536` |
| `RAG_EMBEDDING_API_KEY` | key for the embedding provider (falls back to `OPENAI_API_KEY`) | — |
| `RAG_CHAT_PROVIDER` | `stub`, `anthropic` | `stub` |
| `RAG_CHAT_MODEL` | Claude model id | `claude-opus-5` |
| `RAG_CHAT_EFFORT` | `low`, `medium`, `high`, `xhigh`, `max` | `medium` |
| `ANTHROPIC_API_KEY` | read by the Anthropic SDK when `RAG_CHAT_PROVIDER=anthropic` | — |
| `RAG_VECTOR_STORE` | `memory`, `pgvector` | `memory` |
| `RAG_DATABASE_URL` / `RAG_DATABASE_USER` / `RAG_DATABASE_PASSWORD` | JDBC connection for pgvector | `jdbc:postgresql://localhost:5432/rag` / `rag` / `rag` |

Chunk size, overlap, `top-k` and the similarity floor live under `rag.chunking` and
`rag.retrieval` in `application.yml`.

### Example: OpenAI embeddings + Claude + pgvector

```bash
docker compose up -d                         # Postgres 16 with pgvector on localhost:5432

export RAG_EMBEDDING_PROVIDER=openai
export OPENAI_API_KEY=sk-...
export RAG_CHAT_PROVIDER=anthropic
export ANTHROPIC_API_KEY=sk-ant-...
export RAG_VECTOR_STORE=pgvector
./mvnw spring-boot:run
```

The schema (`rag_documents`, `rag_chunks` with a `vector(N)` column and an HNSW index) is created
on startup. `N` is taken from `RAG_EMBEDDING_DIMENSIONS`, so pick the embedding model before the
first run; changing it later means dropping the tables and re-ingesting.

### Example: Voyage embeddings (the provider Anthropic recommends alongside Claude)

```bash
export RAG_EMBEDDING_PROVIDER=voyage
export RAG_EMBEDDING_MODEL=voyage-3.5
export RAG_EMBEDDING_DIMENSIONS=1024
export RAG_EMBEDDING_API_KEY=pa-...
```

Voyage embeds queries and documents in different modes (`input_type`), which the
`VoyageEmbeddingModel` sets automatically.

## HTTP API

| Method | Path | Body / params | Returns |
|--------|------|---------------|---------|
| `POST` | `/api/documents` | multipart `file` | `201` `{documentId, name, contentType, chunkCount, characters, replaced, ingestedAt}` |
| `POST` | `/api/documents/text` | `{"name": "...", "text": "..."}` | same as above |
| `GET` | `/api/documents` | — | list of documents |
| `DELETE` | `/api/documents/{id}` | — | `204`, or `404` if unknown |
| `POST` | `/api/query` | `{"question": "...", "topK": 5}` (`topK` optional, 1–20) | `{question, answer, sources[], model, grounded, usage}` |
| `GET` | `/api/search` | `q`, optional `k` | the retrieved chunks with scores, no LLM call |
| `GET` | `/actuator/health` | — | `{"status":"UP"}` |

`sources[i].index` matches the `[n]` citations in `answer`. Errors come back as
`{"status", "error", "message", "details"}`: `400` for invalid input, `413` for uploads over
25 MB, `422` when no text can be extracted, `502` when the embedding or LLM provider fails.

## Layout

```
src/main/java/com/messpulse/rag/
├── RagApplication.java          Spring Boot entry point
├── config/                      RagProperties (rag.* binding) and RagConfiguration (picks implementations)
├── domain/                      DocumentSummary, Chunk, ScoredChunk records
├── ingestion/                   DocumentParser, RecursiveTextChunker, IngestionService
├── embedding/                   EmbeddingModel + Hashing / OpenAI / Voyage implementations
├── store/                       VectorStore + InMemory / PgVector implementations, VectorMath
├── retrieval/                   Retriever
├── generation/                  PromptBuilder, ChatModel + Anthropic / Stub, RagService
└── api/                         REST controllers, DTOs, error mapping
src/test/java/...                Unit tests per stage plus RagApiTest (end-to-end over HTTP, offline)
docker-compose.yml               Postgres + pgvector for durable storage
```

## Design notes and limits

- **The hashing embedding model is lexical, not semantic.** It scores texts by shared words, so
  "when is dinner" finds "Dinner is served..." but not "evening meal timings". It exists to make
  the pipeline testable without a network; switch to OpenAI or Voyage for real retrieval quality.
- **Embedding model and store are coupled.** Chunks embedded with one model cannot be searched with
  another. If you change `RAG_EMBEDDING_PROVIDER`/`MODEL`/`DIMENSIONS`, re-ingest everything.
- **One document, one vector space, no re-ranking.** Retrieval is pure cosine top-k. A cross-encoder
  re-ranker or hybrid keyword search would be the natural next stage between `Retriever` and
  `PromptBuilder`.
- **Ingestion is synchronous.** A large PDF is parsed, chunked and embedded inside the HTTP request.
  For bulk loads, put a queue in front of `IngestionService`.
- **No authentication.** The API is meant to sit behind the main MessPulse app or a gateway.
- **Claude refusals surface as `502`** with the model's explanation rather than being retried on a
  different model.
