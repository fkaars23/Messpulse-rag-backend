package com.messpulse.rag.domain;

/** A chunk returned by a similarity search, with its cosine similarity to the query (1 = identical). */
public record ScoredChunk(Chunk chunk, double score) {
}
