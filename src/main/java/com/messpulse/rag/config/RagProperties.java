package com.messpulse.rag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Typed view of the {@code rag.*} block in application.yml. */
@ConfigurationProperties(prefix = "rag")
public record RagProperties(
        Chunking chunking,
        Retrieval retrieval,
        Embedding embedding,
        Chat chat,
        Store vectorStore) {

    public record Chunking(
            @DefaultValue("500") int size,
            @DefaultValue("50") int overlap) {
    }

    public record Retrieval(
            @DefaultValue("5") int topK,
            @DefaultValue("0") double minScore) {
    }

    public record Embedding(
            @DefaultValue("hashing") Provider provider,
            @DefaultValue("text-embedding-3-small") String model,
            @DefaultValue("1536") int dimensions,
            String apiKey,
            String baseUrl,
            @DefaultValue("64") int batchSize) {

        public enum Provider { HASHING, OPENAI, VOYAGE }
    }

    public record Chat(
            @DefaultValue("stub") Provider provider,
            @DefaultValue("claude-opus-5") String model,
            @DefaultValue("8192") long maxTokens,
            @DefaultValue("medium") String effort) {

        public enum Provider { STUB, ANTHROPIC }
    }

    public record Store(
            @DefaultValue("memory") Type type,
            String url,
            String username,
            String password) {

        public enum Type { MEMORY, PGVECTOR }
    }
}
