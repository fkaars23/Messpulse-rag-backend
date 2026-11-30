package com.messpulse.rag.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.messpulse.rag.domain.Chunk;
import com.messpulse.rag.domain.DocumentSummary;
import com.messpulse.rag.domain.ScoredChunk;

class InMemoryVectorStoreTest {

    private final InMemoryVectorStore store = new InMemoryVectorStore();

    @Test
    void returnsNearestChunksFirst() {
        store.replaceDocument(doc("d1", 3), List.of(
                chunk("d1", 0, 1f, 0f, 0f),
                chunk("d1", 1, 0f, 1f, 0f),
                chunk("d1", 2, 0.9f, 0.1f, 0f)));

        List<ScoredChunk> hits = store.similaritySearch(new float[] { 1f, 0f, 0f }, 2, 0.0);

        assertThat(hits).extracting(h -> h.chunk().index()).containsExactly(0, 2);
        assertThat(hits.get(0).score()).isGreaterThan(hits.get(1).score());
    }

    @Test
    void appliesMinScoreAndTopK() {
        store.replaceDocument(doc("d1", 2), List.of(chunk("d1", 0, 1f, 0f, 0f), chunk("d1", 1, 0f, 1f, 0f)));

        assertThat(store.similaritySearch(new float[] { 1f, 0f, 0f }, 10, 0.5)).hasSize(1);
        assertThat(store.similaritySearch(new float[] { 1f, 1f, 0f }, 1, 0.0)).hasSize(1);
    }

    @Test
    void replaceDocumentDiscardsOldChunks() {
        store.replaceDocument(doc("d1", 2), List.of(chunk("d1", 0, 1f, 0f, 0f), chunk("d1", 1, 0f, 1f, 0f)));
        store.replaceDocument(doc("d1", 1), List.of(chunk("d1", 0, 0f, 0f, 1f)));

        assertThat(store.chunkCount()).isEqualTo(1);
        assertThat(store.findDocument("d1")).map(DocumentSummary::chunkCount).contains(1);
    }

    @Test
    void deleteRemovesDocumentAndChunks() {
        store.replaceDocument(doc("d1", 1), List.of(chunk("d1", 0, 1f, 0f, 0f)));

        assertThat(store.deleteDocument("d1")).isTrue();
        assertThat(store.deleteDocument("d1")).isFalse();
        assertThat(store.listDocuments()).isEmpty();
        assertThat(store.similaritySearch(new float[] { 1f, 0f, 0f }, 5, 0.0)).isEmpty();
    }

    private static DocumentSummary doc(String id, int chunks) {
        return new DocumentSummary(id, id + ".txt", "text/plain", chunks, 100, Instant.now());
    }

    private static Chunk chunk(String docId, int index, float... embedding) {
        return new Chunk(Chunk.idFor(docId, index), docId, docId + ".txt", index, "chunk " + index, embedding);
    }
}
