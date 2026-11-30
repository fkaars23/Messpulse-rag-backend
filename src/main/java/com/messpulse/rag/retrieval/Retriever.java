package com.messpulse.rag.retrieval;

import java.util.List;

import org.springframework.stereotype.Component;

import com.messpulse.rag.config.RagProperties;
import com.messpulse.rag.domain.ScoredChunk;
import com.messpulse.rag.embedding.EmbeddingModel;
import com.messpulse.rag.store.VectorStore;

/**
 * Online pipeline steps 1-2: embed the question with the same model used at ingestion, then
 * pull the closest chunks from the store. The question and the documents must share one
 * vector space for the comparison to mean anything.
 */
@Component
public class Retriever {

    private final EmbeddingModel embeddingModel;
    private final VectorStore vectorStore;
    private final RagProperties.Retrieval settings;

    public Retriever(EmbeddingModel embeddingModel, VectorStore vectorStore, RagProperties properties) {
        this.embeddingModel = embeddingModel;
        this.vectorStore = vectorStore;
        this.settings = properties.retrieval();
    }

    public List<ScoredChunk> retrieve(String question, int topK) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("question must not be blank");
        }
        if (topK <= 0) {
            throw new IllegalArgumentException("topK must be positive");
        }
        float[] queryVector = embeddingModel.embedQuery(question.strip());
        return vectorStore.similaritySearch(queryVector, topK, settings.minScore());
    }

    public int defaultTopK() {
        return settings.topK();
    }
}
