package com.messpulse.rag.ingestion;

/** Clean text extracted from a raw file, plus what Tika detected about it. */
public record ParsedDocument(String text, String contentType, String title) {
}
