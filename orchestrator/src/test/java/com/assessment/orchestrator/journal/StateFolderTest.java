package com.assessment.orchestrator.journal;

import com.assessment.orchestrator.state.NodeStatus;
import com.assessment.orchestrator.state.WorkflowRun;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StateFolderTest {

    private static AuditEvent event(long seq, String nodeId, EventType type, int attempt) {
        return new AuditEvent(seq, "r1", Instant.parse("2026-08-13T00:00:00Z"), nodeId, type, attempt,
                Actor.SYSTEM, null, null);
    }

    @Test
    void fold_whenEventSequenceRunsNodeToCompletion_rebuildsNodeStatusAsPassed() {
        List<AuditEvent> events = List.of(
                event(1, null, EventType.RUN_STARTED, 0),
                event(2, "n1", EventType.NODE_STARTED, 1),
                event(3, "n1", EventType.NODE_PASSED, 1)
        );

        WorkflowRun run = new StateFolder().fold(events);

        assertEquals(NodeStatus.PASSED, run.executions().get("n1").status());
    }

    @Test
    void fold_whenJournalHasApprovalGranted_resumesFromBlockedNode() {
        List<AuditEvent> events = List.of(
                event(1, null, EventType.RUN_STARTED, 0),
                event(2, "n1", EventType.APPROVAL_REQUESTED, 1),
                event(3, "n1", EventType.APPROVAL_GRANTED, 1)
        );

        WorkflowRun run = new StateFolder().fold(events);

        assertEquals(NodeStatus.PENDING, run.executions().get("n1").status());
    }
}
