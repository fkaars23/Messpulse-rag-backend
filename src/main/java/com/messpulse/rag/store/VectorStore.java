package com.messpulse.rag.store;

import java.util.List;
import java.util.Optional;

import com.messpulse.rag.domain.Chunk;
import com.messpulse.rag.domain.DocumentSummary;
import com.messpulse.rag.domain.ScoredChunk;

/** Ingestion step 4 and retrieval step 2: persists chunk vectors and finds the nearest ones to a query. */
public interface VectorStore {

    /** Stores a document and its chunks, discarding any earlier chunks with the same document id. */
    void replaceDocument(DocumentSummary document, List<Chunk> chunks);

    /**
     * Returns up to {@code topK} chunks ordered by descending cosine similarity to the query,
     * dropping anything that scores below {@code minScore}.
     */
    List<ScoredChunk> similaritySearch(float[] queryEmbedding, int topK, double minScore);

    /** @return true when a document with that id existed and has been removed */
    boolean deleteDocument(String documentId);

    Optional<DocumentSummary> findDocument(String documentId);

    List<DocumentSummary> listDocuments();
}
