package com.messpulse.rag.generation;

/** The LLM provider failed or declined to answer. Maps to HTTP 502. */
public class GenerationException extends RuntimeException {

    public GenerationException(String message) {
        super(message);
    }

    public GenerationException(String message, Throwable cause) {
        super(message, cause);
    }
}
