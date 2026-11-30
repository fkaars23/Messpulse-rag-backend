package com.messpulse.rag.embedding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.messpulse.rag.store.VectorMath;

class HashingEmbeddingModelTest {

    private final HashingEmbeddingModel model = new HashingEmbeddingModel(256);

    @Test
    void vectorsHaveConfiguredDimensionAndUnitLength() {
        float[] v = model.embedQuery("Dinner is served at 7:30 PM in the hostel mess");

        assertThat(v).hasSize(256);
        assertThat(Math.sqrt(VectorMath.dot(v, v))).isCloseTo(1.0, within(1e-5));
    }

    @Test
    void isDeterministic() {
        assertThat(model.embedQuery("same text")).containsExactly(model.embedQuery("same text"));
    }

    @Test
    void relatedTextScoresHigherThanUnrelatedText() {
        float[] query = model.embedQuery("When is dinner served in the mess?");
        List<float[]> docs = model.embedDocuments(List.of(
                "Dinner is served in the mess from 7:30 PM to 9:30 PM.",
                "The laundry room accepts clothes on Tuesday and Friday mornings."));

        double related = VectorMath.cosine(query, docs.get(0));
        double unrelated = VectorMath.cosine(query, docs.get(1));

        assertThat(related).isGreaterThan(unrelated);
    }

    @Test
    void embedsBatchesInOrder() {
        List<float[]> vectors = model.embedDocuments(List.of("alpha beta", "gamma delta", "alpha beta"));

        assertThat(vectors).hasSize(3);
        assertThat(vectors.get(0)).containsExactly(vectors.get(2));
        assertThat(VectorMath.cosine(vectors.get(0), vectors.get(1))).isLessThan(0.5);
    }
}
