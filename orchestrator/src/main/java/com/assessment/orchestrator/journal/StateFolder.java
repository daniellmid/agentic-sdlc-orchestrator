package com.assessment.orchestrator.journal;

import com.assessment.orchestrator.state.NodeExecution;
import com.assessment.orchestrator.state.NodeStatus;
import com.assessment.orchestrator.state.RunContext;
import com.assessment.orchestrator.state.RunStatus;
import com.assessment.orchestrator.state.WorkflowRun;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Rebuilds a {@link WorkflowRun} by folding over the append-only journal.
 * State is never mutated and persisted directly — this is the only way a
 * {@code WorkflowRun} is produced.
 *
 * <p>Two fields of {@code WorkflowRun} cannot be derived from
 * {@link AuditEvent} alone and are left unset here: {@code scenarioId} and
 * {@code graph} live on the {@code Dag} loaded from scenario config, not on
 * individual events. Likewise {@code RunContext} is folded empty — decision
 * and artifact detail is richer than what an audit line carries; the running
 * engine assembles it as agents produce output. The engine composes the full
 * picture by combining this fold with the loaded {@code Dag}.
 */
public final class StateFolder {

    public WorkflowRun fold(List<AuditEvent> events) {
        String runId = null;
        RunStatus status = RunStatus.RUNNING;
        Map<String, NodeExecutionState> nodeStates = new LinkedHashMap<>();

        for (AuditEvent event : events) {
            if (event.runId() != null) {
                runId = event.runId();
            }
            switch (event.type()) {
                case RUN_STARTED -> status = RunStatus.RUNNING;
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
                }
                case NODE_FAILED -> {
                    NodeExecutionState state = nodeState(nodeStates, event);
                    state.status = NodeStatus.FAILED;
                    state.endedAt = event.ts();
                }
                case GATE_ENTRY_BLOCKED, GATE_EXIT_BLOCKED ->
                        nodeState(nodeStates, event).status = NodeStatus.BLOCKED;
                case RETRY_SCHEDULED -> nodeState(nodeStates, event).status = NodeStatus.PENDING;
                case ROLLBACK_COMPLETED -> nodeState(nodeStates, event).status = NodeStatus.ROLLED_BACK;
                case NODE_MARKED_STALE -> nodeState(nodeStates, event).status = NodeStatus.STALE;
                default -> {
                    // GATE_ENTRY_PASSED, GATE_EXIT_PASSED, POLICY_VIOLATION, ROLLBACK_STARTED,
                    // DECISION_RECORDED, REPLAN_TRIGGERED: no node-status transition.
                }
            }
        }

        Map<String, NodeExecution> executions = new LinkedHashMap<>();
        nodeStates.forEach((nodeId, state) -> executions.put(nodeId, state.toNodeExecution(nodeId)));

        return new WorkflowRun(runId, null, status, null, executions, new RunContext(Map.of(), List.of()));
    }

    private static NodeExecutionState nodeState(Map<String, NodeExecutionState> nodeStates, AuditEvent event) {
        NodeExecutionState state = nodeStates.computeIfAbsent(event.nodeId(), id -> new NodeExecutionState(event.attempt()));
        state.attempt = event.attempt();
        return state;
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
