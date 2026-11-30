package com.messpulse.rag.embedding;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Shared plumbing for hosted embedding APIs that follow the OpenAI response shape
 * ({@code {"data":[{"index":0,"embedding":[...]}]}}): batching, bearer auth, retries on
 * 429/5xx, and JSON decoding.
 */
abstract class RestEmbeddingModel implements EmbeddingModel {

    private static final Logger log = LoggerFactory.getLogger(RestEmbeddingModel.class);
    private static final int MAX_ATTEMPTS = 3;

    private final HttpClient http;
    private final ObjectMapper json = new ObjectMapper();
    private final URI endpoint;
    private final String apiKey;
    private final String model;
    private final int dimensions;
    private final int batchSize;

    protected RestEmbeddingModel(URI endpoint, String apiKey, String model, int dimensions, int batchSize) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("Embedding provider needs an API key (rag.embedding.api-key)");
        }
        this.endpoint = endpoint;
        this.apiKey = apiKey;
        this.model = model;
        this.dimensions = dimensions;
        this.batchSize = Math.max(1, batchSize);
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    /** Builds the provider-specific JSON body for one batch. */
    protected abstract Map<String, Object> requestBody(List<String> texts, boolean isQuery);

    protected String model() {
        return model;
    }

    @Override
    public int dimensions() {
        return dimensions;
    }

    @Override
    public List<float[]> embedDocuments(List<String> texts) {
        List<float[]> all = new ArrayList<>(texts.size());
        for (int from = 0; from < texts.size(); from += batchSize) {
            List<String> batch = texts.subList(from, Math.min(from + batchSize, texts.size()));
            all.addAll(call(batch, false));
        }
        return all;
    }

    @Override
    public float[] embedQuery(String text) {
        return call(List.of(text), true).get(0);
    }

    private List<float[]> call(List<String> texts, boolean isQuery) {
        if (texts.isEmpty()) {
            return List.of();
        }
        String body;
        try {
            body = json.writeValueAsString(requestBody(texts, isQuery));
        } catch (IOException e) {
            throw new EmbeddingException("Could not serialise embedding request", e);
        }
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(60))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        for (int attempt = 1; ; attempt++) {
            HttpResponse<String> response;
            try {
                response = http.send(request, HttpResponse.BodyHandlers.ofString());
            } catch (IOException e) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw new EmbeddingException(name() + " unreachable after " + attempt + " attempts", e);
                }
                backoff(attempt);
                continue;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new EmbeddingException("Interrupted while calling " + name(), e);
            }
            int status = response.statusCode();
            if (status == 200) {
                return parse(response.body(), texts.size());
            }
            boolean retryable = status == 429 || status >= 500;
            if (!retryable || attempt >= MAX_ATTEMPTS) {
                throw new EmbeddingException(name() + " returned HTTP " + status + ": " + truncate(response.body()));
            }
            log.warn("{} returned HTTP {} (attempt {}/{}), retrying", name(), status, attempt, MAX_ATTEMPTS);
            backoff(attempt);
        }
    }

    private List<float[]> parse(String body, int expected) {
        JsonNode data;
        try {
            data = json.readTree(body).path("data");
        } catch (IOException e) {
            throw new EmbeddingException(name() + " returned malformed JSON", e);
        }
        if (!data.isArray() || data.size() != expected) {
            throw new EmbeddingException(name() + " returned " + data.size() + " embeddings for " + expected + " inputs");
        }
        float[][] vectors = new float[expected][];
        for (JsonNode item : data) {
            JsonNode values = item.path("embedding");
            int index = item.path("index").asInt(-1);
            if (index < 0 || index >= expected || !values.isArray()) {
                throw new EmbeddingException(name() + " returned an embedding without a valid index");
            }
            if (values.size() != dimensions) {
                throw new EmbeddingException(name() + " returned " + values.size() + "-dimensional vectors but "
                        + dimensions + " were configured (rag.embedding.dimensions)");
            }
            float[] vector = new float[dimensions];
            for (int i = 0; i < dimensions; i++) {
                vector[i] = (float) values.get(i).asDouble();
            }
            vectors[index] = vector;
        }
        return List.of(vectors);
    }

    private static void backoff(int attempt) {
        try {
            Thread.sleep(500L * (1L << attempt));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String truncate(String s) {
        return s == null ? "" : s.length() <= 300 ? s : s.substring(0, 300) + "...";
    }
}
