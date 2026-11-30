package com.messpulse.rag.domain;

import java.time.Instant;

/** One ingested source document. Chunks reference it by {@code id}. */
public record DocumentSummary(
        String id,
        String name,
        String contentType,
        int chunkCount,
        int characters,
        Instant ingestedAt) {
}
