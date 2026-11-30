package com.messpulse.rag.embedding;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Voyage AI {@code /v1/embeddings}, the embedding provider Anthropic recommends alongside Claude.
 * Suggested model {@code voyage-3.5} with 1024 dimensions. Voyage distinguishes query and
 * document inputs, which improves retrieval, so {@code input_type} is set on every request.
 */
public final class VoyageEmbeddingModel extends RestEmbeddingModel {

    public static final String DEFAULT_BASE_URL = "https://api.voyageai.com/v1";

    public VoyageEmbeddingModel(String baseUrl, String apiKey, String model, int dimensions, int batchSize) {
        super(URI.create(stripSlash(baseUrl == null || baseUrl.isBlank() ? DEFAULT_BASE_URL : baseUrl) + "/embeddings"),
                apiKey, model, dimensions, batchSize);
    }

    @Override
    protected Map<String, Object> requestBody(List<String> texts, boolean isQuery) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model());
        body.put("input", texts);
        body.put("input_type", isQuery ? "query" : "document");
        body.put("output_dimension", dimensions());
        return body;
    }

    @Override
    public String name() {
        return "voyage/" + model();
    }

    private static String stripSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
