package com.messpulse.rag.config;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.messpulse.rag.embedding.EmbeddingModel;
import com.messpulse.rag.embedding.HashingEmbeddingModel;
import com.messpulse.rag.embedding.OpenAiEmbeddingModel;
import com.messpulse.rag.embedding.VoyageEmbeddingModel;
import com.messpulse.rag.generation.AnthropicChatModel;
import com.messpulse.rag.generation.ChatModel;
import com.messpulse.rag.generation.StubChatModel;
import com.messpulse.rag.ingestion.RecursiveTextChunker;
import com.messpulse.rag.ingestion.TextChunker;
import com.messpulse.rag.store.InMemoryVectorStore;
import com.messpulse.rag.store.PgVectorStore;
import com.messpulse.rag.store.VectorStore;

/**
 * Chooses the concrete pipeline components from {@code rag.*} properties. Every stage is an
 * interface, so swapping providers is a configuration change rather than a code change.
 */
@Configuration
@EnableConfigurationProperties(RagProperties.class)
public class RagConfiguration {

    private static final Logger log = LoggerFactory.getLogger(RagConfiguration.class);

    @Bean
    TextChunker textChunker(RagProperties properties) {
        return new RecursiveTextChunker(properties.chunking().size(), properties.chunking().overlap());
    }

    @Bean
    EmbeddingModel embeddingModel(RagProperties properties) {
        RagProperties.Embedding e = properties.embedding();
        EmbeddingModel model = switch (e.provider()) {
            case HASHING -> new HashingEmbeddingModel(e.dimensions());
            case OPENAI -> new OpenAiEmbeddingModel(e.baseUrl(), e.apiKey(), e.model(), e.dimensions(), e.batchSize());
            case VOYAGE -> new VoyageEmbeddingModel(e.baseUrl(), e.apiKey(), e.model(), e.dimensions(), e.batchSize());
        };
        log.info("Embedding model: {} ({} dimensions)", model.name(), model.dimensions());
        return model;
    }

    @Bean
    ChatModel chatModel(RagProperties properties) {
        RagProperties.Chat c = properties.chat();
        ChatModel model = switch (c.provider()) {
            case STUB -> new StubChatModel();
            case ANTHROPIC -> new AnthropicChatModel(AnthropicOkHttpClient.fromEnv(), c.model(), c.maxTokens(),
                    c.effort());
        };
        log.info("Chat model: {}", model.name());
        return model;
    }

    @Bean
    @ConditionalOnProperty(name = "rag.vector-store.type", havingValue = "memory", matchIfMissing = true)
    VectorStore inMemoryVectorStore() {
        log.info("Vector store: in-memory (documents are lost on restart)");
        return new InMemoryVectorStore();
    }

    /** Only assembled when pgvector is selected, so the default profile needs no database at all. */
    @Configuration
    @ConditionalOnProperty(name = "rag.vector-store.type", havingValue = "pgvector")
    static class PgVectorConfiguration {

        @Bean
        DataSource dataSource(RagProperties properties) {
            RagProperties.Store store = properties.vectorStore();
            return DataSourceBuilder.create()
                    .url(store.url())
                    .username(store.username())
                    .password(store.password())
                    .build();
        }

        @Bean
        VectorStore pgVectorStore(DataSource dataSource, EmbeddingModel embeddingModel) {
            PgVectorStore store = new PgVectorStore(new JdbcTemplate(dataSource),
                    new DataSourceTransactionManager(dataSource), embeddingModel.dimensions());
            store.initialiseSchema();
            log.info("Vector store: pgvector ({} dimensions)", embeddingModel.dimensions());
            return store;
        }
    }
}
