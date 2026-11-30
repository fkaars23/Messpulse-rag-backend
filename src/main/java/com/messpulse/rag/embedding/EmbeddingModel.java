package com.messpulse.rag.embedding;

import java.util.List;

/**
 * Ingestion step 3 (and the first step of every query): turns text into a vector whose
 * direction captures its meaning, so that similar passages end up close together.
 */
public interface EmbeddingModel {

    /** Embeds passages that are about to be stored. Returned vectors are in input order. */
    List<float[]> embedDocuments(List<String> texts);

    /**
     * Embeds a search query. Some providers train separate query/document modes; the default
     * simply reuses the document path.
     */
    default float[] embedQuery(String text) {
        return embedDocuments(List.of(text)).get(0);
    }

    /** Length of every vector this model produces. Must match the vector store's column width. */
    int dimensions();

    /** Human-readable identifier, reported in API responses. */
    String name();
}
