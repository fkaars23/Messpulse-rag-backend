package com.messpulse.rag.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/** Body of {@code POST /api/query}. {@code topK} is optional and falls back to {@code rag.retrieval.top-k}. */
public record QueryRequest(
        @NotBlank(message = "question must not be blank") String question,
        @Min(1) @Max(20) Integer topK) {
}
