package com.messpulse.rag.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class VectorMathTest {

    @Test
    void cosineOfIdenticalVectorsIsOne() {
        float[] v = { 1f, 2f, 3f };
        assertThat(VectorMath.cosine(v, v)).isCloseTo(1.0, within(1e-6));
    }

    @Test
    void cosineOfOrthogonalVectorsIsZero() {
        assertThat(VectorMath.cosine(new float[] { 1f, 0f }, new float[] { 0f, 1f })).isCloseTo(0.0, within(1e-6));
    }

    @Test
    void cosineWithZeroVectorIsZeroNotNaN() {
        assertThat(VectorMath.cosine(new float[] { 0f, 0f }, new float[] { 1f, 1f })).isEqualTo(0.0);
    }

    @Test
    void normaliseScalesToUnitLength() {
        float[] v = VectorMath.normalise(new float[] { 3f, 4f });
        assertThat(v[0]).isCloseTo(0.6f, within(1e-6f));
        assertThat(v[1]).isCloseTo(0.8f, within(1e-6f));
    }

    @Test
    void rejectsMismatchedLengths() {
        assertThatThrownBy(() -> VectorMath.dot(new float[2], new float[3]))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mismatch");
    }

    @Test
    void formatsPgVectorLiteral() {
        assertThat(VectorMath.toPgVectorLiteral(new float[] { 0.5f, -1f, 2.25f })).isEqualTo("[0.5,-1.0,2.25]");
    }
}
