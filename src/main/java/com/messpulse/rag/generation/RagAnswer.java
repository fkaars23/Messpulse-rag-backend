package com.messpulse.rag.generation;

import java.util.List;

import com.messpulse.rag.domain.ScoredChunk;

/**
 * The service-level result of one question.
 *
 * @param grounded false when nothing relevant was retrieved and the LLM was therefore not called
 */
public record RagAnswer(
        String question,
        String answer,
        List<ScoredChunk> sources,
        String model,
        boolean grounded,
        long inputTokens,
        long outputTokens) {

    public static RagAnswer withoutContext(String question) {
        return new RagAnswer(question,
                "I could not find anything in the ingested documents that relates to this question. "
                        + "Try rephrasing it, or ingest the document that covers it.",
                List.of(), null, false, 0, 0);
    }
}
