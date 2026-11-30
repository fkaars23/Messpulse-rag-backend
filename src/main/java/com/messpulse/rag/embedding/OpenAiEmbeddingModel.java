package com.messpulse.rag.embedding;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI {@code /v1/embeddings} (default model {@code text-embedding-3-small}, 1536 dimensions).
 * The {@code dimensions} parameter lets text-embedding-3 models return shortened vectors.
 */
public final class OpenAiEmbeddingModel extends RestEmbeddingModel {

    public static final String DEFAULT_BASE_URL = "https://api.openai.com/v1";

    public OpenAiEmbeddingModel(String baseUrl, String apiKey, String model, int dimensions, int batchSize) {
        super(URI.create(stripSlash(baseUrl == null || baseUrl.isBlank() ? DEFAULT_BASE_URL : baseUrl) + "/embeddings"),
                apiKey, model, dimensions, batchSize);
    }

    @Override
    protected Map<String, Object> requestBody(List<String> texts, boolean isQuery) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model());
        body.put("input", texts);
        body.put("dimensions", dimensions());
        body.put("encoding_format", "float");
        return body;
    }

    @Override
    public String name() {
        return "openai/" + model();
    }

    private static String stripSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
