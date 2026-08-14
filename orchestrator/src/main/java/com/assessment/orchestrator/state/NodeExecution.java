package com.assessment.orchestrator.state;

import java.time.Instant;

/** DESIGN.md §2.2. */
public record NodeExecution(
        String nodeId, int attempt, NodeStatus status,
        Instant startedAt, Instant endedAt,
        String inputHash, String outputRef
) {
}
