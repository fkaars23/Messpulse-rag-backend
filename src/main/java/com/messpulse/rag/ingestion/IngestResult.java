package com.messpulse.rag.ingestion;

import com.messpulse.rag.domain.DocumentSummary;

/**
 * Outcome of one ingestion.
 *
 * @param replaced true when a document with identical text was already stored and has been re-indexed
 */
public record IngestResult(DocumentSummary document, boolean replaced) {
}
