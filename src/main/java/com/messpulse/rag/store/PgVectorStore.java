package com.messpulse.rag.store;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.messpulse.rag.domain.Chunk;
import com.messpulse.rag.domain.DocumentSummary;
import com.messpulse.rag.domain.ScoredChunk;

/**
 * Durable store on Postgres with the pgvector extension.
 *
 * <p>Chunks live in {@code rag_chunks} with a {@code vector(N)} column, indexed with HNSW for
 * approximate nearest-neighbour search. {@code <=>} is pgvector's cosine-distance operator,
 * so similarity is {@code 1 - distance}. The query vector is sent as a text literal and cast
 * with {@code ::vector}, which keeps the JDBC layer free of driver-specific types.
 */
public final class PgVectorStore implements VectorStore {

    private static final RowMapper<DocumentSummary> DOCUMENT_ROW = (rs, i) -> new DocumentSummary(
            rs.getString("id"), rs.getString("name"), rs.getString("content_type"), rs.getInt("chunk_count"),
            rs.getInt("characters"), rs.getTimestamp("ingested_at").toInstant());

    private static final RowMapper<ScoredChunk> HIT_ROW = (rs, i) -> new ScoredChunk(
            new Chunk(rs.getString("id"), rs.getString("document_id"), rs.getString("name"), rs.getInt("chunk_index"),
                    rs.getString("content"), null),
            1.0 - rs.getDouble("distance"));

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final int dimensions;

    public PgVectorStore(JdbcTemplate jdbc, PlatformTransactionManager transactionManager, int dimensions) {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(transactionManager);
        this.dimensions = dimensions;
    }

    /** Creates the extension, tables and index if they are missing. Safe to run on every start. */
    public void initialiseSchema() {
        jdbc.execute("CREATE EXTENSION IF NOT EXISTS vector");
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS rag_documents (
                    id           TEXT PRIMARY KEY,
                    name         TEXT NOT NULL,
                    content_type TEXT,
                    chunk_count  INTEGER NOT NULL,
                    characters   INTEGER NOT NULL,
                    ingested_at  TIMESTAMPTZ NOT NULL DEFAULT now()
                )""");
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS rag_chunks (
                    id          TEXT PRIMARY KEY,
                    document_id TEXT NOT NULL REFERENCES rag_documents(id) ON DELETE CASCADE,
                    chunk_index INTEGER NOT NULL,
                    content     TEXT NOT NULL,
                    embedding   vector(%d) NOT NULL
                )""".formatted(dimensions));
        jdbc.execute("CREATE INDEX IF NOT EXISTS rag_chunks_embedding_idx "
                + "ON rag_chunks USING hnsw (embedding vector_cosine_ops)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS rag_chunks_document_idx ON rag_chunks (document_id)");
    }

    @Override
    public void replaceDocument(DocumentSummary document, List<Chunk> chunks) {
        tx.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM rag_documents WHERE id = ?", document.id());
            jdbc.update("INSERT INTO rag_documents (id, name, content_type, chunk_count, characters, ingested_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?)",
                    document.id(), document.name(), document.contentType(), document.chunkCount(),
                    document.characters(), Timestamp.from(document.ingestedAt()));
            jdbc.batchUpdate("INSERT INTO rag_chunks (id, document_id, chunk_index, content, embedding) "
                    + "VALUES (?, ?, ?, ?, ?::vector)",
                    chunks, 200, (ps, chunk) -> {
                        ps.setString(1, chunk.id());
                        ps.setString(2, chunk.documentId());
                        ps.setInt(3, chunk.index());
                        ps.setString(4, chunk.text());
                        ps.setString(5, VectorMath.toPgVectorLiteral(chunk.embedding()));
                    });
        });
    }

    @Override
    public List<ScoredChunk> similaritySearch(float[] queryEmbedding, int topK, double minScore) {
        String literal = VectorMath.toPgVectorLiteral(queryEmbedding);
        // Ordering by the raw distance expression is what lets Postgres use the HNSW index.
        List<ScoredChunk> hits = jdbc.query("""
                SELECT c.id, c.document_id, d.name, c.chunk_index, c.content,
                       c.embedding <=> ?::vector AS distance
                FROM rag_chunks c
                JOIN rag_documents d ON d.id = c.document_id
                ORDER BY c.embedding <=> ?::vector
                LIMIT ?""", HIT_ROW, literal, literal, topK);
        return hits.stream().filter(hit -> hit.score() >= minScore).toList();
    }

    @Override
    public boolean deleteDocument(String documentId) {
        return jdbc.update("DELETE FROM rag_documents WHERE id = ?", documentId) > 0;
    }

    @Override
    public Optional<DocumentSummary> findDocument(String documentId) {
        return jdbc.query("SELECT * FROM rag_documents WHERE id = ?", DOCUMENT_ROW, documentId).stream().findFirst();
    }

    @Override
    public List<DocumentSummary> listDocuments() {
        return jdbc.query("SELECT * FROM rag_documents ORDER BY ingested_at DESC", DOCUMENT_ROW);
    }
}
