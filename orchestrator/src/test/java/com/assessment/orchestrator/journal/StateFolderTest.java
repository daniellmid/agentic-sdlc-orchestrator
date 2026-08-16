package com.assessment.orchestrator.journal;

import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.Decision;
import com.assessment.orchestrator.state.NodeStatus;
import com.assessment.orchestrator.state.WorkflowRun;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StateFolderTest {

    private static AuditEvent event(long seq, String nodeId, EventType type, int attempt) {
        return eventWithDetail(seq, nodeId, type, attempt, null);
    }

    private static AuditEvent eventWithDetail(long seq, String nodeId, EventType type, int attempt, String detail) {
        return new AuditEvent(seq, "r1", Instant.parse("2026-08-13T00:00:00Z"), nodeId, type, attempt,
                Actor.SYSTEM, detail, null);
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

    @Test
    void fold_whenRunStartedCarriesScenarioId_reconstructsScenarioId() {
        List<AuditEvent> events = List.of(
                eventWithDetail(1, null, EventType.RUN_STARTED, 0,
                        "{\"scenarioId\":\"greenfield\",\"requirement\":\"Build a URL shortener\"}")
        );

        WorkflowRun run = new StateFolder().fold(events);

        assertEquals("greenfield", run.scenarioId());
    }

    @Test
    void fold_whenJournalHasDecisionRecordedEvents_rebuildsDecisionListWithDerivedFromIntact() {
        String d1 = "{\"decisionId\":\"d1\",\"nodeId\":\"architecture\",\"question\":\"key encoding\","
                + "\"choice\":\"Base62\",\"rationale\":\"natural key\",\"derivedFrom\":[]}";
        String d2 = "{\"decisionId\":\"d2\",\"nodeId\":\"implementation\",\"question\":\"pk type\","
                + "\"choice\":\"Base62 short code\",\"rationale\":\"matches architecture decision\","
                + "\"derivedFrom\":[\"d1\"]}";
        List<AuditEvent> events = List.of(
                eventWithDetail(1, "architecture", EventType.DECISION_RECORDED, 1, d1),
                eventWithDetail(2, "implementation", EventType.DECISION_RECORDED, 1, d2)
        );

        WorkflowRun run = new StateFolder().fold(events);

        List<Decision> decisions = run.context().decisions();
        assertEquals(2, decisions.size());
        Decision second = decisions.get(1);
        assertEquals("d2", second.decisionId());
        assertEquals(List.of("d1"), second.derivedFrom());
    }

    @Test
    void fold_whenJournalHasNodePassedEvents_rebuildsArtifactMap() {
        String artifactJson = "{\"nodeId\":\"implementation\",\"kind\":\"source\","
                + "\"path\":\"target-app/src\",\"contentHash\":\"abc123\"}";
        List<AuditEvent> events = List.of(
                eventWithDetail(1, "implementation", EventType.NODE_PASSED, 1, artifactJson)
        );

        WorkflowRun run = new StateFolder().fold(events);

        Artifact artifact = run.context().artifacts().get("implementation");
        assertEquals("source", artifact.kind());
        assertEquals("abc123", artifact.contentHash());
    }

    @Test
    void foldApprovals_whenGrantsAreScopeDistinct_tracksNodeAndPolicyScopeSeparately() {
        List<AuditEvent> events = List.of(
                eventWithDetail(1, "a", EventType.APPROVAL_REQUESTED, 0, "{\"scope\":\"NODE\"}"),
                eventWithDetail(2, "a", EventType.APPROVAL_GRANTED, 0, "{\"scope\":\"NODE\"}"),
                eventWithDetail(3, "a", EventType.APPROVAL_REQUESTED, 1, "{\"scope\":\"POLICY\",\"ruleId\":\"CHG-001\"}"),
                eventWithDetail(4, "a", EventType.APPROVAL_GRANTED, 1, "{\"scope\":\"POLICY\",\"ruleId\":\"CHG-001\"}")
        );

        ApprovalGrants grants = new StateFolder().foldApprovals(events);

        assertTrue(grants.isNodeApproved("a"));
        assertTrue(grants.isPolicyApproved("a", "CHG-001"));
        assertFalse(grants.isPolicyApproved("a", "SEC-004"));
    }

    @Test
    void foldApprovals_whenOnlyPolicyScopeGranted_doesNotSatisfyNodeScope() {
        List<AuditEvent> events = List.of(
                eventWithDetail(1, "a", EventType.APPROVAL_GRANTED, 1, "{\"scope\":\"POLICY\",\"ruleId\":\"CHG-001\"}")
        );

        ApprovalGrants grants = new StateFolder().foldApprovals(events);

        assertFalse(grants.isNodeApproved("a"));
        assertTrue(grants.isPolicyApproved("a", "CHG-001"));
    }

    @Test
    void foldApprovals_whenDetailIsLegacyPlainString_treatsItAsNodeScopeGrant() {
        List<AuditEvent> events = List.of(
                eventWithDetail(1, "a", EventType.APPROVAL_GRANTED, 0, "awaiting human approval")
        );

        ApprovalGrants grants = new StateFolder().foldApprovals(events);

        assertTrue(grants.isNodeApproved("a"));
    }
}
