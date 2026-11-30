package com.messpulse.rag.embedding;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.messpulse.rag.store.VectorMath;

/**
 * Offline stand-in for a real embedding model: feature hashing over lower-cased word tokens.
 *
 * <p>Each token is hashed to one of {@code dimensions} buckets with a pseudo-random sign, the
 * counts are accumulated, and the vector is L2-normalised. Two texts that share vocabulary
 * therefore score high on cosine similarity. It knows nothing about synonyms or meaning, but
 * it is deterministic, needs no network or API key, and exercises the whole pipeline in tests
 * and local development.
 */
public final class HashingEmbeddingModel implements EmbeddingModel {

    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");

    private final int dimensions;

    public HashingEmbeddingModel(int dimensions) {
        if (dimensions < 8) {
            throw new IllegalArgumentException("dimensions must be at least 8, got " + dimensions);
        }
        this.dimensions = dimensions;
    }

    @Override
    public List<float[]> embedDocuments(List<String> texts) {
        return texts.stream().map(this::embed).toList();
    }

    @Override
    public int dimensions() {
        return dimensions;
    }

    @Override
    public String name() {
        return "hashing-" + dimensions;
    }

    private float[] embed(String text) {
        float[] vector = new float[dimensions];
        for (String token : NON_WORD.split(text.toLowerCase(Locale.ROOT))) {
            if (token.length() < 2) {
                continue;
            }
            int hash = mix(token.hashCode());
            int bucket = Math.floorMod(hash >>> 1, dimensions);
            vector[bucket] += (hash & 1) == 0 ? 1f : -1f;
        }
        return VectorMath.normalise(vector);
    }

    /** Avalanche mixer so that similar short strings do not land in neighbouring buckets. */
    private static int mix(int x) {
        x ^= x >>> 16;
        x *= 0x7feb352d;
        x ^= x >>> 15;
        x *= 0x846ca68b;
        x ^= x >>> 16;
        return x;
    }
}
