package com.assessment.urlshortener.model;

import java.time.Instant;

public record StatsResponse(String code, String url, long clicks, Instant createdAt) {
}
