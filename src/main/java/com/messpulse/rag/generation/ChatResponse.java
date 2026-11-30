package com.messpulse.rag.generation;

/** What came back from the LLM, plus the token usage so callers can watch cost. */
public record ChatResponse(String text, String model, long inputTokens, long outputTokens, String stopReason) {
}
