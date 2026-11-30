package com.messpulse.rag.ingestion;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.messpulse.rag.domain.Chunk;
import com.messpulse.rag.domain.DocumentSummary;
import com.messpulse.rag.embedding.EmbeddingModel;
import com.messpulse.rag.store.VectorStore;

/**
 * The offline pipeline: parse, chunk, embed, store.
 *
 * <p>A document's id is a hash of its normalised text, so ingesting the same content twice
 * replaces the earlier copy instead of duplicating it.
 */
@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final DocumentParser parser;
    private final TextChunker chunker;
    private final EmbeddingModel embeddingModel;
    private final VectorStore vectorStore;

    public IngestionService(DocumentParser parser, TextChunker chunker, EmbeddingModel embeddingModel,
            VectorStore vectorStore) {
        this.parser = parser;
        this.chunker = chunker;
        this.embeddingModel = embeddingModel;
        this.vectorStore = vectorStore;
    }

    /** Ingests a binary file (PDF, DOCX, HTML, TXT, ...). Detection is by content, with the name as a hint. */
    public IngestResult ingestFile(String fileName, InputStream content) {
        ParsedDocument parsed = parser.parse(content, fileName);
        return ingest(fileName, parsed.text(), parsed.contentType());
    }

    /** Ingests text that is already clean, skipping the parser. */
    public IngestResult ingestText(String name, String text) {
        String normalised = DocumentParser.normalise(text);
        if (normalised.isEmpty()) {
            throw new IllegalArgumentException("text must not be blank");
        }
        return ingest(name, normalised, "text/plain");
    }

    private IngestResult ingest(String name, String text, String contentType) {
        String documentId = contentHash(text);
        boolean replaced = vectorStore.findDocument(documentId).isPresent();

        List<String> pieces = chunker.chunk(text);
        List<float[]> vectors = embeddingModel.embedDocuments(pieces);
        if (vectors.size() != pieces.size()) {
            throw new IllegalStateException("Embedding model returned " + vectors.size()
                    + " vectors for " + pieces.size() + " chunks");
        }

        List<Chunk> chunks = new ArrayList<>(pieces.size());
        for (int i = 0; i < pieces.size(); i++) {
            chunks.add(new Chunk(Chunk.idFor(documentId, i), documentId, name, i, pieces.get(i), vectors.get(i)));
        }
        DocumentSummary document = new DocumentSummary(documentId, name, contentType, chunks.size(), text.length(),
                Instant.now());
        vectorStore.replaceDocument(document, chunks);

        log.info("Ingested {} ({}): {} chars, {} chunks{}", name, contentType, text.length(), chunks.size(),
                replaced ? " (replaced existing copy)" : "");
        return new IngestResult(document, replaced);
    }

    private static String contentHash(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 12);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the JVM spec", e);
        }
    }
}
