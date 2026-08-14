package com.assessment.orchestrator.graph;

/** DESIGN.md §2.1. */
public record RetryPolicy(int maxAttempts, long backoffMs, boolean rollbackOnExhaustion) {
}
