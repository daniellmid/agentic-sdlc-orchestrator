package com.assessment.orchestrator.engine;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.agent.Agent;
import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.gate.Gate;
import com.assessment.orchestrator.gate.GateResult;
import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.graph.Dag;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.graph.RetryPolicy;
import com.assessment.orchestrator.journal.Actor;
import com.assessment.orchestrator.journal.ApprovalGrants;
import com.assessment.orchestrator.journal.AuditEvent;
import com.assessment.orchestrator.journal.EventType;
import com.assessment.orchestrator.journal.JournalReader;
import com.assessment.orchestrator.journal.JournalWriter;
import com.assessment.orchestrator.journal.StateFolder;
import com.assessment.orchestrator.policy.PolicyEngine;
import com.assessment.orchestrator.policy.PolicyViolation;
import com.assessment.orchestrator.policy.Severity;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.Decision;
import com.assessment.orchestrator.state.NodeExecution;
import com.assessment.orchestrator.state.NodeStatus;
import com.assessment.orchestrator.state.RunContext;
import com.assessment.orchestrator.state.WorkflowRun;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * The execution loop, DESIGN.md §3. Levels come from {@link Dag#executionLevels()}
 * and run on a fixed thread pool sized to the widest level; each level joins
 * fully before the next starts. Every state transition is journaled before
 * its effect takes place — {@code NODE_STARTED} before the agent runs,
 * {@code RETRY_SCHEDULED} before backing off, {@code ROLLBACK_STARTED} before
 * discarding a failed attempt's output, {@code SAFE_STOP} before returning.
 *
 * <p>After each attempt, {@link PolicyEngine#evaluate} runs against the
 * agent's result. {@code BLOCK} violations fail the attempt (same path as a
 * failed exit gate); {@code REQUIRE_APPROVAL} violations park the whole run
 * — checked ahead of exit-gate/BLOCK outcomes, since a human checkpoint
 * preempts an automatic fail/retry; {@code WARN} violations are journaled
 * and execution continues. Every violation, regardless of severity, emits a
 * {@code POLICY_VIOLATION} event carrying its ruleId.
 */
public final class Executor {

    private final Dag dag;
    private final JournalWriter writer;
    private final JournalReader reader;
    private final GateRegistry gateRegistry;
    private final Map<AgentType, Agent> agents;
    private final PolicyEngine policyEngine;
    private final Path stopFlagPath;
    private final StateFolder folder = new StateFolder();
    private final ObjectMapper mapper = new ObjectMapper();

    public Executor(Dag dag, JournalWriter writer, JournalReader reader, GateRegistry gateRegistry,
                     Map<AgentType, Agent> agents, PolicyEngine policyEngine, Path stopFlagPath) {
        this.dag = dag;
        this.writer = writer;
        this.reader = reader;
        this.gateRegistry = gateRegistry;
        this.agents = Map.copyOf(agents);
        this.policyEngine = policyEngine;
        this.stopFlagPath = stopFlagPath;
    }

    public WorkflowRun run(String runId, String scenarioId) {
        dag.validateAcyclic();

        List<AuditEvent> history = reader.readAll();
        if (history.isEmpty()) {
            writer.append(runId, null, EventType.RUN_STARTED, 0, Actor.SYSTEM, runStartedDetail(scenarioId), null);
            history = reader.readAll();
        }
        WorkflowRun current = folder.fold(history);

        List<Set<String>> levels = dag.executionLevels();
        int poolSize = Math.max(1, levels.stream().mapToInt(Set::size).max().orElse(1));
        ExecutorService pool = Executors.newFixedThreadPool(poolSize);
        try {
            for (Set<String> level : levels) {
                if (Files.exists(stopFlagPath)) {
                    writer.append(runId, null, EventType.SAFE_STOP, 0, Actor.SYSTEM, "stop.flag present", null);
                    return folder.fold(reader.readAll());
                }

                WorkflowRun levelSnapshot = current;
                List<String> ready = level.stream()
                        .filter(nodeId -> isReady(nodeId, levelSnapshot))
                        .toList();
                if (ready.isEmpty()) {
                    continue;
                }

                List<AuditEvent> historySnapshot = history;
                List<String> awaitingApproval = ready.stream()
                        .filter(nodeId -> needsApproval(dag.nodes().get(nodeId), historySnapshot))
                        .toList();
                if (!awaitingApproval.isEmpty()) {
                    for (String nodeId : awaitingApproval) {
                        writer.append(runId, nodeId, EventType.APPROVAL_REQUESTED, 0, Actor.SYSTEM,
                                toJson(Map.of("scope", "NODE")), null);
                    }
                    return folder.fold(reader.readAll());
                }

                List<Callable<Boolean>> tasks = ready.stream()
                        .<Callable<Boolean>>map(nodeId ->
                                () -> executeNode(runId, dag.nodes().get(nodeId), levelSnapshot.context()))
                        .toList();
                List<Future<Boolean>> futures = pool.invokeAll(tasks);
                boolean anyParked = false;
                for (Future<Boolean> future : futures) {
                    if (future.get()) {
                        anyParked = true;
                    }
                }
                if (anyParked) {
                    return folder.fold(reader.readAll());
                }

                history = reader.readAll();
                current = folder.fold(history);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OrchestrationException("Executor interrupted", e);
        } catch (ExecutionException e) {
            throw new OrchestrationException("Node execution failed", e.getCause());
        } finally {
            pool.shutdown();
        }

        current = folder.fold(reader.readAll());
        boolean anyFailed = current.executions().values().stream()
                .anyMatch(execution -> execution.status() == NodeStatus.FAILED);
        writer.append(runId, null, anyFailed ? EventType.RUN_FAILED : EventType.RUN_COMPLETED, 0, Actor.SYSTEM,
                null, null);
        return folder.fold(reader.readAll());
    }

    private boolean isReady(String nodeId, WorkflowRun run) {
        NodeExecution existing = run.executions().get(nodeId);
        if (existing != null && existing.status() == NodeStatus.PASSED) {
            return false;
        }
        Node node = dag.nodes().get(nodeId);
        return node.dependsOn().stream().allMatch(dep -> {
            NodeExecution depExecution = run.executions().get(dep);
            return depExecution != null && depExecution.status() == NodeStatus.PASSED;
        });
    }

    private boolean needsApproval(Node node, List<AuditEvent> history) {
        if (!node.requiresApproval()) {
            return false;
        }
        return !folder.foldApprovals(history).isNodeApproved(node.id());
    }

    /** @return true if this node's attempt parked the whole run awaiting approval. */
    private boolean executeNode(String runId, Node node, RunContext context) {
        Agent agent = agents.get(node.type());
        if (agent == null) {
            throw new OrchestrationException("No agent registered for type " + node.type());
        }

        for (Gate gate : gateRegistry.resolve(node.entryGateIds())) {
            GateResult result = gate.check(node, context);
            if (!result.passed()) {
                writer.append(runId, node.id(), EventType.GATE_ENTRY_BLOCKED, 0, Actor.SYSTEM, result.message(),
                        null);
                return false;
            }
        }
        if (!node.entryGateIds().isEmpty()) {
            writer.append(runId, node.id(), EventType.GATE_ENTRY_PASSED, 0, Actor.SYSTEM, null, null);
        }

        // Captured once: no external `approve` can land mid-run() (it only ever runs
        // between separate process invocations), so this stays valid for every attempt.
        ApprovalGrants grants = folder.foldApprovals(reader.readAll());

        RetryPolicy policy = node.retryPolicy();
        int attempt = 1;
        List<String> priorViolationMessages = List.of();
        while (true) {
            writer.append(runId, node.id(), EventType.NODE_STARTED, attempt, Actor.AGENT, null, null);

            AgentResult result;
            try {
                result = agent.execute(node, context, attempt, priorViolationMessages, runId);
            } catch (OrchestrationException e) {
                priorViolationMessages = List.of();
                writer.append(runId, node.id(), EventType.NODE_FAILED, attempt, Actor.AGENT, e.getMessage(), null);
                if (scheduleRetryOrRollback(runId, node, attempt, policy)) {
                    attempt++;
                    continue;
                }
                return false;
            }
            RunContext attemptContext = merge(context, result);

            GateResult failedExitGate = null;
            for (Gate gate : gateRegistry.resolve(node.exitGateIds())) {
                GateResult gateResult = gate.check(node, attemptContext);
                if (!gateResult.passed()) {
                    failedExitGate = gateResult;
                    break;
                }
            }

            List<PolicyViolation> violations = policyEngine.evaluate(node, context, result);
            for (PolicyViolation violation : violations) {
                writer.append(runId, node.id(), EventType.POLICY_VIOLATION, attempt, Actor.SYSTEM,
                        toJson(Map.of("ruleId", violation.ruleId(), "severity", violation.severity().name(),
                                "message", violation.message())),
                        null);
            }
            // A rule already granted for this node does not re-block it — without this
            // check, every retry re-evaluates the same rule against the same kind of
            // output and re-parks forever, since granting an approval doesn't change
            // what the rule matches on.
            List<PolicyViolation> unresolvedApprovals = violations.stream()
                    .filter(v -> v.severity() == Severity.REQUIRE_APPROVAL)
                    .filter(v -> !grants.isPolicyApproved(node.id(), v.ruleId()))
                    .toList();
            boolean blockedByPolicy = violations.stream().anyMatch(v -> v.severity() == Severity.BLOCK);

            if (!unresolvedApprovals.isEmpty()) {
                for (PolicyViolation violation : unresolvedApprovals) {
                    writer.append(runId, node.id(), EventType.APPROVAL_REQUESTED, attempt, Actor.SYSTEM,
                            toJson(Map.of("scope", "POLICY", "ruleId", violation.ruleId())), null);
                }
                return true;
            }

            if (result.success() && failedExitGate == null && !blockedByPolicy) {
                if (!node.exitGateIds().isEmpty()) {
                    writer.append(runId, node.id(), EventType.GATE_EXIT_PASSED, attempt, Actor.SYSTEM, null, null);
                }
                Artifact artifact = result.artifacts().isEmpty() ? null : result.artifacts().get(0);
                writer.append(runId, node.id(), EventType.NODE_PASSED, attempt, Actor.AGENT,
                        artifact != null ? toJson(artifact) : null, null);
                for (Decision decision : result.decisions()) {
                    writer.append(runId, node.id(), EventType.DECISION_RECORDED, attempt, Actor.AGENT,
                            toJson(decision), null);
                }
                return false;
            }

            String failureDetail = failedExitGate != null ? failedExitGate.message()
                    : blockedByPolicy ? violations.get(0).message() : result.rawOutput();
            if (failedExitGate != null) {
                writer.append(runId, node.id(), EventType.GATE_EXIT_BLOCKED, attempt, Actor.SYSTEM,
                        failedExitGate.message(), null);
            }
            writer.append(runId, node.id(), EventType.NODE_FAILED, attempt, Actor.AGENT, failureDetail, null);

            // Only policy BLOCKs carry forward as corrective feedback — a gate failure or an
            // unsuccessful-but-policy-clean result isn't a rule the agent was told and broke.
            priorViolationMessages = blockedByPolicy
                    ? violations.stream()
                            .filter(v -> v.severity() == Severity.BLOCK)
                            .map(PolicyViolation::message)
                            .toList()
                    : List.of();

            if (scheduleRetryOrRollback(runId, node, attempt, policy)) {
                attempt++;
                continue;
            }
            return false;
        }
    }

    /**
     * Journals the retry-or-give-up decision after a {@code NODE_FAILED} has
     * already been written. @return true if the caller should retry (after
     * backing off), false if it should give up (rollback already journaled).
     */
    private boolean scheduleRetryOrRollback(String runId, Node node, int attempt, RetryPolicy policy) {
        if (attempt < policy.maxAttempts()) {
            writer.append(runId, node.id(), EventType.RETRY_SCHEDULED, attempt, Actor.SYSTEM, null, null);
            sleep(policy.backoffMs());
            return true;
        }
        writer.append(runId, node.id(), EventType.ROLLBACK_STARTED, attempt, Actor.SYSTEM, null, null);
        writer.append(runId, node.id(), EventType.ROLLBACK_COMPLETED, attempt, Actor.SYSTEM, null, null);
        return false;
    }

    private static RunContext merge(RunContext base, AgentResult result) {
        Map<String, Artifact> artifacts = new LinkedHashMap<>(base.artifacts());
        for (Artifact artifact : result.artifacts()) {
            artifacts.put(artifact.nodeId(), artifact);
        }
        List<Decision> decisions = new ArrayList<>(base.decisions());
        decisions.addAll(result.decisions());
        return new RunContext(artifacts, decisions);
    }

    private static void sleep(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OrchestrationException("Interrupted during retry backoff", e);
        }
    }

    private String runStartedDetail(String scenarioId) {
        return toJson(Map.of("scenarioId", scenarioId));
    }

    private String toJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (IOException e) {
            throw new OrchestrationException("Failed to serialize journal payload", e);
        }
    }
}
