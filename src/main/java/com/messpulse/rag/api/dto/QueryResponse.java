package com.messpulse.rag.api.dto;

import java.util.List;
import java.util.stream.IntStream;

import com.messpulse.rag.generation.RagAnswer;

/** Body returned by {@code POST /api/query}. */
public record QueryResponse(
        String question,
        String answer,
        List<SourceDto> sources,
        String model,
        boolean grounded,
        Usage usage) {

    public record Usage(long inputTokens, long outputTokens) {
    }

    public static QueryResponse from(RagAnswer answer) {
        List<SourceDto> sources = IntStream.range(0, answer.sources().size())
                .mapToObj(i -> SourceDto.from(i + 1, answer.sources().get(i)))
                .toList();
        return new QueryResponse(answer.question(), answer.answer(), sources, answer.model(), answer.grounded(),
                new Usage(answer.inputTokens(), answer.outputTokens()));
    }
}
