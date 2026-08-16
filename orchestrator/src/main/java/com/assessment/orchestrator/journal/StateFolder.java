package com.assessment.orchestrator.journal;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.Decision;
import com.assessment.orchestrator.state.NodeExecution;
import com.assessment.orchestrator.state.NodeStatus;
import com.assessment.orchestrator.state.RunContext;
import com.assessment.orchestrator.state.RunStatus;
import com.assessment.orchestrator.state.WorkflowRun;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Rebuilds a {@link WorkflowRun} by folding over the append-only journal.
 * State is never mutated and persisted directly — this is the only way a
 * {@code WorkflowRun} is produced.
 *
 * <p>Payloads are carried as JSON in {@link AuditEvent#detail()}:
 * {@code RUN_STARTED} carries {@code {"scenarioId": "...", "requirement": "..."}};
 * {@code DECISION_RECORDED} carries a serialized {@link Decision}, including
 * {@code derivedFrom}; {@code NODE_PASSED} carries a serialized
 * {@link Artifact}. Folding these reconstructs {@code WorkflowRun.scenarioId}
 * and the full {@link RunContext} (decision lineage and artifacts) from the
 * journal alone.
 *
 * <p>{@code WorkflowRun.graph} is the one field left out. The {@code Dag} is
 * not an event payload — it is loaded from scenario YAML, keyed by the
 * {@code scenarioId} recovered here. That boundary (journal owns run state;
 * scenario config owns graph structure) is deliberate: the engine composes
 * the full picture by combining this fold's output with the loaded
 * {@code Dag}.
 */
public final class StateFolder {

    private final ObjectMapper mapper = JournalJson.newMapper();

    public WorkflowRun fold(List<AuditEvent> events) {
        String runId = null;
        String scenarioId = null;
        RunStatus status = RunStatus.RUNNING;
        Map<String, NodeExecutionState> nodeStates = new LinkedHashMap<>();
        List<Decision> decisions = new ArrayList<>();
        Map<String, Artifact> artifacts = new LinkedHashMap<>();

        for (AuditEvent event : events) {
            if (event.runId() != null) {
                runId = event.runId();
            }
            switch (event.type()) {
                case RUN_STARTED -> {
                    status = RunStatus.RUNNING;
                    if (event.detail() != null) {
                        scenarioId = parseScenarioId(event.detail());
                    }
                }
                case RUN_COMPLETED -> status = RunStatus.COMPLETED;
                case RUN_FAILED -> status = RunStatus.FAILED;
                case SAFE_STOP -> status = RunStatus.STOPPED;
                case APPROVAL_REQUESTED -> {
                    status = RunStatus.AWAITING_APPROVAL;
                    nodeState(nodeStates, event).status = NodeStatus.BLOCKED;
                }
                case APPROVAL_GRANTED -> {
                    nodeState(nodeStates, event).status = NodeStatus.PENDING;
                    if (status == RunStatus.AWAITING_APPROVAL) {
                        status = RunStatus.RUNNING;
                    }
                }
                case APPROVAL_DENIED -> {
                    nodeState(nodeStates, event).status = NodeStatus.FAILED;
                    if (status == RunStatus.AWAITING_APPROVAL) {
                        status = RunStatus.FAILED;
                    }
                }
                case NODE_READY -> nodeState(nodeStates, event).status = NodeStatus.PENDING;
                case NODE_STARTED -> {
                    NodeExecutionState state = nodeState(nodeStates, event);
                    state.status = NodeStatus.RUNNING;
                    state.startedAt = event.ts();
                }
                case NODE_PASSED -> {
                    NodeExecutionState state = nodeState(nodeStates, event);
                    state.status = NodeStatus.PASSED;
                    state.endedAt = event.ts();
                    if (event.detail() != null) {
                        Artifact artifact = parseArtifact(event.detail());
                        artifacts.put(artifact.nodeId(), artifact);
                    }
                }
                case NODE_FAILED -> {
                    NodeExecutionState state = nodeState(nodeStates, event);
                    state.status = NodeStatus.FAILED;
                    state.endedAt = event.ts();
                }
                case GATE_ENTRY_BLOCKED, GATE_EXIT_BLOCKED ->
                        nodeState(nodeStates, event).status = NodeStatus.BLOCKED;
                case RETRY_SCHEDULED -> nodeState(nodeStates, event).status = NodeStatus.PENDING;
                // §3 pseudocode: "rollback(snapshot); emit ROLLBACK_COMPLETED; mark FAILED" —
                // retry exhaustion ends in FAILED, not ROLLED_BACK. ROLLED_BACK is reserved for
                // a future replan-triggered rollback, which is a different trigger than this one.
                case ROLLBACK_COMPLETED -> nodeState(nodeStates, event).status = NodeStatus.FAILED;
                case NODE_MARKED_STALE -> nodeState(nodeStates, event).status = NodeStatus.STALE;
                case DECISION_RECORDED -> decisions.add(parseDecision(event.detail()));
                default -> {
                    // GATE_ENTRY_PASSED, GATE_EXIT_PASSED, POLICY_VIOLATION, ROLLBACK_STARTED,
                    // REPLAN_TRIGGERED: no node-status or context transition.
                }
            }
        }

        Map<String, NodeExecution> executions = new LinkedHashMap<>();
        nodeStates.forEach((nodeId, state) -> executions.put(nodeId, state.toNodeExecution(nodeId)));

        RunContext context = new RunContext(artifacts, decisions);
        return new WorkflowRun(runId, scenarioId, status, null, executions, context);
    }

    /**
     * Which approval requests have actually been granted, split by scope —
     * used by the executor to decide whether a node-level or a
     * policy-triggered approval requirement is satisfied. The two must never
     * satisfy each other; see {@link ApprovalGrants}.
     */
    public ApprovalGrants foldApprovals(List<AuditEvent> events) {
        Set<String> nodeScope = new LinkedHashSet<>();
        Set<ApprovalGrants.PolicyGrant> policyScope = new LinkedHashSet<>();
        for (AuditEvent event : events) {
            if (event.type() != EventType.APPROVAL_GRANTED) {
                continue;
            }
            ApprovalDetail detail = parseApprovalDetail(event.detail());
            if ("POLICY".equals(detail.scope()) && detail.ruleId() != null) {
                policyScope.add(new ApprovalGrants.PolicyGrant(event.nodeId(), detail.ruleId()));
            } else {
                nodeScope.add(event.nodeId());
            }
        }
        return new ApprovalGrants(nodeScope, policyScope);
    }

    private record ApprovalDetail(String scope, String ruleId) {
    }

    private ApprovalDetail parseApprovalDetail(String detailJson) {
        if (detailJson == null || detailJson.isBlank()) {
            return new ApprovalDetail("NODE", null);
        }
        try {
            JsonNode node = mapper.readTree(detailJson);
            String scope = node.path("scope").asText("NODE");
            String ruleId = node.hasNonNull("ruleId") ? node.path("ruleId").asText() : null;
            return new ApprovalDetail(scope, ruleId);
        } catch (IOException e) {
            // Pre-fix journals used a plain string detail ("awaiting human approval"),
            // not JSON — treat anything unparseable as a legacy NODE-scope grant rather
            // than fail closed on old, already-committed runs.
            return new ApprovalDetail("NODE", null);
        }
    }

    private static NodeExecutionState nodeState(Map<String, NodeExecutionState> nodeStates, AuditEvent event) {
        NodeExecutionState state = nodeStates.computeIfAbsent(event.nodeId(), id -> new NodeExecutionState(event.attempt()));
        state.attempt = event.attempt();
        return state;
    }

    private String parseScenarioId(String detailJson) {
        try {
            return mapper.readTree(detailJson).path("scenarioId").asText(null);
        } catch (IOException e) {
            throw new OrchestrationException("Failed to parse RUN_STARTED payload: " + detailJson, e);
        }
    }

    private Decision parseDecision(String detailJson) {
        try {
            return mapper.readValue(detailJson, Decision.class);
        } catch (IOException e) {
            throw new OrchestrationException("Failed to parse DECISION_RECORDED payload: " + detailJson, e);
        }
    }

    private Artifact parseArtifact(String detailJson) {
        try {
            return mapper.readValue(detailJson, Artifact.class);
        } catch (IOException e) {
            throw new OrchestrationException("Failed to parse NODE_PASSED payload: " + detailJson, e);
        }
    }

    private static final class NodeExecutionState {
        int attempt;
        NodeStatus status = NodeStatus.PENDING;
        java.time.Instant startedAt;
        java.time.Instant endedAt;

        NodeExecutionState(int attempt) {
            this.attempt = attempt;
        }

        NodeExecution toNodeExecution(String nodeId) {
            return new NodeExecution(nodeId, attempt, status, startedAt, endedAt, null, null);
        }
    }
}
