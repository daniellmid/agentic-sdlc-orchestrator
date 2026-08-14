package com.assessment.urlshortener.model;

/** The uniform error response shape returned by the global exception handler. */
public record Error(int code, String status, String message, Object details, String traceId) {
}
