package com.assessment.orchestrator.metrics;

import java.time.Duration;

/** DESIGN.md §6: pure aggregation over the journal. */
public record RunMetrics(
        double successRate,
        int retryCount,
        int rollbackCount,
        Duration mttr,
        Duration endToEndLatency,
        int approvalCount,
        int policyViolations
) {
}
