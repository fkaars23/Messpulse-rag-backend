package com.messpulse.rag.domain;

/**
 * A slice of a document together with its embedding.
 *
 * @param embedding the vector for {@code text}; may be {@code null} when a store loads chunks
 *                  back without their vectors (only the similarity score is needed then)
 */
public record Chunk(
        String id,
        String documentId,
        String documentName,
        int index,
        String text,
        float[] embedding) {

    public static String idFor(String documentId, int index) {
        return documentId + ":" + index;
    }
}
