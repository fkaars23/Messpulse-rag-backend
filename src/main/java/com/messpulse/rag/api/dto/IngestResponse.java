package com.messpulse.rag.api.dto;

import java.time.Instant;

import com.messpulse.rag.ingestion.IngestResult;

/** Body returned by both ingestion endpoints. */
public record IngestResponse(
        String documentId,
        String name,
        String contentType,
        int chunkCount,
        int characters,
        boolean replaced,
        Instant ingestedAt) {

    public static IngestResponse from(IngestResult result) {
        var d = result.document();
        return new IngestResponse(d.id(), d.name(), d.contentType(), d.chunkCount(), d.characters(), result.replaced(),
                d.ingestedAt());
    }
}
