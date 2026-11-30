package com.messpulse.rag.ingestion;

/** Raised when a file cannot be turned into clean text. Maps to HTTP 422. */
public class DocumentParseException extends RuntimeException {

    public DocumentParseException(String message) {
        super(message);
    }

    public DocumentParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
