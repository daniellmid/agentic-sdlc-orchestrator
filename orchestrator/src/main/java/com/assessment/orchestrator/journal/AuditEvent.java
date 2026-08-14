package com.assessment.orchestrator.journal;

import java.time.Instant;

/**
 * One line of the append-only journal. DESIGN.md §2.4. {@code seq} is
 * assigned by {@link JournalWriter} and is monotonic per run.
 */
public record AuditEvent(
        long seq, String runId, Instant ts,
        String nodeId, EventType type, int attempt,
        Actor actor,
        String detail, String payloadHash
) {
}
