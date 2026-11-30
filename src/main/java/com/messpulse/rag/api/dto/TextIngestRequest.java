package com.messpulse.rag.api.dto;

import jakarta.validation.constraints.NotBlank;

/** Body of {@code POST /api/documents/text}: raw text that needs no parsing. */
public record TextIngestRequest(
        @NotBlank(message = "name must not be blank") String name,
        @NotBlank(message = "text must not be blank") String text) {
}
