package com.messpulse.rag.api.dto;

import java.util.List;

/** Uniform error body: {@code {"status":400,"error":"Bad Request","message":"...","details":[...]}}. */
public record ApiError(int status, String error, String message, List<String> details) {
}
