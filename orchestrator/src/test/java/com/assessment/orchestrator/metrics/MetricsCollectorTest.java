package com.assessment.orchestrator.metrics;

import com.assessment.orchestrator.journal.Actor;
import com.assessment.orchestrator.journal.AuditEvent;
import com.assessment.orchestrator.journal.EventType;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MetricsCollectorTest {

    private static final Instant T0 = Instant.parse("2026-08-14T00:00:00Z");

    private static AuditEvent event(long seq, String nodeId, EventType type, long offsetSeconds) {
        return new AuditEvent(seq, "r1", T0.plusSeconds(offsetSeconds), nodeId, type, 1, Actor.SYSTEM, null, null);
    }

    @Test
    void collect_whenJournalHasMixedOutcomes_computesExpectedMetrics() {
        List<AuditEvent> events = List.of(
                event(1, null, EventType.RUN_STARTED, 0),
                event(2, "a", EventType.NODE_STARTED, 1),
                event(3, "a", EventType.NODE_FAILED, 2),
                event(4, "a", EventType.RETRY_SCHEDULED, 2),
                event(5, "a", EventType.NODE_STARTED, 5),
                event(6, "a", EventType.NODE_PASSED, 6),
                event(7, "b", EventType.NODE_STARTED, 6),
                event(8, "b", EventType.NODE_FAILED, 7),
                event(9, "b", EventType.ROLLBACK_STARTED, 7),
                event(10, "b", EventType.ROLLBACK_COMPLETED, 7),
                event(11, "b", EventType.POLICY_VIOLATION, 7),
                event(12, "c", EventType.APPROVAL_REQUESTED, 8),
                event(13, "c", EventType.APPROVAL_GRANTED, 68),
                event(14, "c", EventType.NODE_STARTED, 68),
                event(15, "c", EventType.NODE_PASSED, 69),
                event(16, null, EventType.RUN_COMPLETED, 70)
        );

        RunMetrics metrics = new MetricsCollector().collect(events);

        assertEquals(0.5, metrics.successRate());
        assertEquals(1, metrics.retryCount());
        assertEquals(1, metrics.rollbackCount());
        assertEquals(Duration.ofSeconds(4), metrics.mttr());
        assertEquals(Duration.ofSeconds(10), metrics.endToEndLatency());
        assertEquals(1, metrics.approvalCount());
        assertEquals(1, metrics.policyViolations());
    }

    @Test
    void collect_whenRunHasApprovalWait_endToEndLatencyExcludesAwaitingApprovalTime() {
        List<AuditEvent> events = List.of(
                event(1, null, EventType.RUN_STARTED, 0),
                event(2, null, EventType.APPROVAL_REQUESTED, 10),
                event(3, null, EventType.APPROVAL_GRANTED, 70),
                event(4, null, EventType.RUN_COMPLETED, 80)
        );

        RunMetrics metrics = new MetricsCollector().collect(events);

        assertEquals(Duration.ofSeconds(20), metrics.endToEndLatency());
    }
}
