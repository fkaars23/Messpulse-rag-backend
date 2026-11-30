package com.messpulse.rag.embedding;

/** The embedding provider could not be reached or returned an unusable response. Maps to HTTP 502. */
public class EmbeddingException extends RuntimeException {

    public EmbeddingException(String message) {
        super(message);
    }

    public EmbeddingException(String message, Throwable cause) {
        super(message, cause);
    }
}
