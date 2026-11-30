package com.messpulse.rag.api.dto;

import com.messpulse.rag.domain.ScoredChunk;

/**
 * A retrieved passage as shown to API clients. {@code index} matches the [n] citations in the answer.
 */
public record SourceDto(
        int index,
        String documentId,
        String documentName,
        int chunkIndex,
        double score,
        String text) {

    public static SourceDto from(int index, ScoredChunk hit) {
        return new SourceDto(index, hit.chunk().documentId(), hit.chunk().documentName(), hit.chunk().index(),
                Math.round(hit.score() * 10_000) / 10_000.0, hit.chunk().text());
    }
}
