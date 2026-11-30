package com.messpulse.rag.store;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.messpulse.rag.domain.Chunk;
import com.messpulse.rag.domain.DocumentSummary;
import com.messpulse.rag.domain.ScoredChunk;

/**
 * Brute-force store for development and tests: every search scans all chunks.
 *
 * <p>Embeddings are normalised on insert so a search is one dot product per chunk, which is
 * plenty for a few thousand chunks. Nothing survives a restart; use pgvector for that.
 */
public final class InMemoryVectorStore implements VectorStore {

    private final Map<String, DocumentSummary> documents = new ConcurrentHashMap<>();
    private final Map<String, List<Chunk>> chunksByDocument = new ConcurrentHashMap<>();

    @Override
    public void replaceDocument(DocumentSummary document, List<Chunk> chunks) {
        List<Chunk> normalised = new ArrayList<>(chunks.size());
        for (Chunk chunk : chunks) {
            float[] unit = VectorMath.normalise(chunk.embedding().clone());
            normalised.add(new Chunk(chunk.id(), chunk.documentId(), chunk.documentName(), chunk.index(), chunk.text(), unit));
        }
        chunksByDocument.put(document.id(), List.copyOf(normalised));
        documents.put(document.id(), document);
    }

    @Override
    public List<ScoredChunk> similaritySearch(float[] queryEmbedding, int topK, double minScore) {
        float[] query = VectorMath.normalise(queryEmbedding.clone());
        List<ScoredChunk> scored = new ArrayList<>();
        for (List<Chunk> chunks : chunksByDocument.values()) {
            for (Chunk chunk : chunks) {
                double score = VectorMath.dot(query, chunk.embedding());
                if (score >= minScore) {
                    scored.add(new ScoredChunk(chunk, score));
                }
            }
        }
        scored.sort(Comparator.comparingDouble(ScoredChunk::score).reversed());
        return scored.size() > topK ? List.copyOf(scored.subList(0, topK)) : List.copyOf(scored);
    }

    @Override
    public boolean deleteDocument(String documentId) {
        chunksByDocument.remove(documentId);
        return documents.remove(documentId) != null;
    }

    @Override
    public Optional<DocumentSummary> findDocument(String documentId) {
        return Optional.ofNullable(documents.get(documentId));
    }

    @Override
    public List<DocumentSummary> listDocuments() {
        return documents.values().stream()
                .sorted(Comparator.comparing(DocumentSummary::ingestedAt).reversed())
                .toList();
    }

    public int chunkCount() {
        return chunksByDocument.values().stream().mapToInt(List::size).sum();
    }
}
