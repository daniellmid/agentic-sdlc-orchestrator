package com.assessment.orchestrator.engine;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.agent.Agent;
import com.assessment.orchestrator.agent.AgentResult;
import com.assessment.orchestrator.gate.Gate;
import com.assessment.orchestrator.gate.GateResult;
import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.graph.Dag;
import com.assessment.orchestrator.graph.ImpactLevel;
import com.assessment.orchestrator.graph.Node;
import com.assessment.orchestrator.graph.RetryPolicy;
import com.assessment.orchestrator.journal.Actor;
import com.assessment.orchestrator.journal.AuditEvent;
import com.assessment.orchestrator.journal.EventType;
import com.assessment.orchestrator.journal.JournalReader;
import com.assessment.orchestrator.journal.JournalWriter;
import com.assessment.orchestrator.policy.PolicyEngine;
import com.assessment.orchestrator.policy.PolicyRule;
import com.assessment.orchestrator.policy.Severity;
import com.assessment.orchestrator.state.Artifact;
import com.assessment.orchestrator.state.NodeStatus;
import com.assessment.orchestrator.state.RunContext;
import com.assessment.orchestrator.state.RunStatus;
import com.assessment.orchestrator.state.WorkflowRun;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExecutorTest {

    @TempDir
    Path tempDir;

    private static Node node(String id, Set<String> dependsOn) {
        return node(id, dependsOn, List.of(), List.of(), 1);
    }

    private static Node node(String id, Set<String> dependsOn, List<String> entryGateIds,
                              List<String> exitGateIds, int maxAttempts) {
        return new Node(id, AgentType.IMPLEMENTATION, dependsOn, entryGateIds, exitGateIds,
                new RetryPolicy(maxAttempts, 0L, true), false, ImpactLevel.LOW);
    }

    private static AgentResult passing(String nodeId) {
        return new AgentResult(true, List.of(new Artifact(nodeId, "code", "path/" + nodeId, "hash-" + nodeId)),
                List.of(), List.of(), "ok");
    }

    private static AgentResult failing() {
        return new AgentResult(false, List.of(), List.of(), List.of(), "boom");
    }

    private static Agent agent(BiFunction<Node, RunContext, AgentResult> behavior) {
        return new Agent() {
            @Override
            public AgentType type() {
                return AgentType.IMPLEMENTATION;
            }

            @Override
            public AgentResult execute(Node node, RunContext ctx, int attempt, List<String> priorViolationMessages,
                                        String runId) {
                return behavior.apply(node, ctx);
            }
        };
    }

    private Executor newExecutor(Dag dag, Map<AgentType, Agent> agents, Map<String, Gate> gates,
                                  JournalWriter writer, Path stopFlag) {
        return newExecutor(dag, agents, gates, new PolicyEngine(List.of()), writer, stopFlag);
    }

    private Executor newExecutor(Dag dag, Map<AgentType, Agent> agents, Map<String, Gate> gates,
                                  PolicyEngine policyEngine, JournalWriter writer, Path stopFlag) {
        JournalReader reader = new JournalReader(tempDir.resolve("run.jsonl"));
        return new Executor(dag, writer, reader, new GateRegistry(gates), agents, policyEngine, stopFlag);
    }

    private WorkflowRun runWithFreshJournal(Dag dag, Map<AgentType, Agent> agents, Map<String, Gate> gates)
            throws IOException {
        return runWithFreshJournal(dag, agents, gates, new PolicyEngine(List.of()));
    }

    private WorkflowRun runWithFreshJournal(Dag dag, Map<AgentType, Agent> agents, Map<String, Gate> gates,
                                             PolicyEngine policyEngine) throws IOException {
        Path journalPath = tempDir.resolve("run.jsonl");
        Path stopFlag = tempDir.resolve("stop.flag");
        try (JournalWriter writer = new JournalWriter(journalPath)) {
            Executor executor = newExecutor(dag, agents, gates, policyEngine, writer, stopFlag);
            return executor.run("r1", "scenario");
        }
    }

    // ---------- concurrency ----------

    @Test
    void run_whenNodesAreIndependent_executesThemConcurrently() throws IOException {
        CountDownLatch bothStarted = new CountDownLatch(2);
        Agent agent = agent((node, ctx) -> {
            bothStarted.countDown();
            boolean bothArrived;
            try {
                bothArrived = bothStarted.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                bothArrived = false;
            }
            return bothArrived ? passing(node.id()) : failing();
        });
        Dag dag = new Dag("s", Map.of(
                "a", node("a", Set.of()),
                "b", node("b", Set.of())
        ));

        WorkflowRun run = runWithFreshJournal(dag, Map.of(AgentType.IMPLEMENTATION, agent), Map.of());

        assertEquals(NodeStatus.PASSED, run.executions().get("a").status());
        assertEquals(NodeStatus.PASSED, run.executions().get("b").status());
    }

    // ---------- join barrier ----------

    @Test
    void run_whenLevelHasMultipleNodes_doesNotAdvanceUntilAllComplete() throws IOException {
        List<String> log = new CopyOnWriteArrayList<>();
        Agent agent = agent((node, ctx) -> {
            if (node.id().equals("a")) {
                try {
                    Thread.sleep(150);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            log.add(node.id());
            return passing(node.id());
        });
        Dag dag = new Dag("s", Map.of(
                "a", node("a", Set.of()),
                "b", node("b", Set.of()),
                "c", node("c", Set.of("a", "b"))
        ));

        WorkflowRun run = runWithFreshJournal(dag, Map.of(AgentType.IMPLEMENTATION, agent), Map.of());

        assertEquals(NodeStatus.PASSED, run.executions().get("c").status());
        int indexOfC = log.indexOf("c");
        assertTrue(indexOfC > log.indexOf("a"));
        assertTrue(indexOfC > log.indexOf("b"));
    }

    // ---------- retry + rollback ----------

    @Test
    void run_whenNodeFailsRepeatedly_retriesUpToMaxAttemptsThenRollsBack() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        Agent agent = agent((node, ctx) -> {
            calls.incrementAndGet();
            return failing();
        });
        Dag dag = new Dag("s", Map.of("a", node("a", Set.of(), List.of(), List.of(), 3)));

        WorkflowRun run = runWithFreshJournal(dag, Map.of(AgentType.IMPLEMENTATION, agent), Map.of());

        assertEquals(3, calls.get());
        assertEquals(NodeStatus.FAILED, run.executions().get("a").status());
        assertEquals(RunStatus.FAILED, run.status());

        List<AuditEvent> events = new JournalReader(tempDir.resolve("run.jsonl")).readAll();
        long failedCount = events.stream().filter(e -> e.type() == EventType.NODE_FAILED).count();
        long rollbackCount = events.stream().filter(e -> e.type() == EventType.ROLLBACK_COMPLETED).count();
        assertEquals(3, failedCount);
        assertEquals(1, rollbackCount);
    }

    @Test
    void run_whenAgentThrowsOnFirstTwoAttemptsAndSucceedsOnThird_producesFailedRetryThenPassed() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        Agent agent = agent((node, ctx) -> {
            if (calls.incrementAndGet() < 3) {
                throw new OrchestrationException("malformed JSON from LLM");
            }
            return passing(node.id());
        });
        Dag dag = new Dag("s", Map.of("a", node("a", Set.of(), List.of(), List.of(), 3)));

        WorkflowRun run = runWithFreshJournal(dag, Map.of(AgentType.IMPLEMENTATION, agent), Map.of());

        assertEquals(3, calls.get());
        assertEquals(NodeStatus.PASSED, run.executions().get("a").status());

        List<AuditEvent> events = new JournalReader(tempDir.resolve("run.jsonl")).readAll();
        List<EventType> nodeEventTypes = events.stream()
                .filter(e -> "a".equals(e.nodeId()))
                .map(AuditEvent::type)
                .filter(type -> type == EventType.NODE_STARTED || type == EventType.NODE_FAILED
                        || type == EventType.RETRY_SCHEDULED || type == EventType.NODE_PASSED)
                .toList();
        assertEquals(
                List.of(EventType.NODE_STARTED, EventType.NODE_FAILED, EventType.RETRY_SCHEDULED,
                        EventType.NODE_STARTED, EventType.NODE_FAILED, EventType.RETRY_SCHEDULED,
                        EventType.NODE_STARTED, EventType.NODE_PASSED),
                nodeEventTypes);
    }

    // ---------- safe-stop ----------

    @Test
    void run_whenStopFlagAppearsMidNode_haltsAtBarrierNotMidNode() throws IOException {
        AtomicInteger bCalls = new AtomicInteger();
        Path stopFlag = tempDir.resolve("stop.flag");
        Agent agent = agent((node, ctx) -> {
            if (node.id().equals("a")) {
                try {
                    Files.createFile(stopFlag);
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
                return passing("a");
            }
            bCalls.incrementAndGet();
            return passing("b");
        });
        Dag dag = new Dag("s", Map.of(
                "a", node("a", Set.of()),
                "b", node("b", Set.of("a"))
        ));

        Path journalPath = tempDir.resolve("run.jsonl");
        WorkflowRun run;
        try (JournalWriter writer = new JournalWriter(journalPath)) {
            Executor executor = newExecutor(dag, Map.of(AgentType.IMPLEMENTATION, agent), Map.of(), writer, stopFlag);
            run = executor.run("r1", "scenario");
        }

        assertEquals(NodeStatus.PASSED, run.executions().get("a").status());
        assertEquals(0, bCalls.get());
        assertEquals(RunStatus.STOPPED, run.status());

        List<AuditEvent> events = new JournalReader(journalPath).readAll();
        assertTrue(events.stream().anyMatch(e -> e.type() == EventType.SAFE_STOP));
    }

    // ---------- resume ----------

    @Test
    void run_whenInterruptedMidLevel_resumesCorrectlyFromJournal() throws IOException {
        Path journalPath = tempDir.resolve("run.jsonl");
        try (JournalWriter writer = new JournalWriter(journalPath)) {
            writer.append("r1", null, EventType.RUN_STARTED, 0,
                    com.assessment.orchestrator.journal.Actor.SYSTEM, "{\"scenarioId\":\"s\"}", null);
            writer.append("r1", "a", EventType.NODE_STARTED, 1,
                    com.assessment.orchestrator.journal.Actor.AGENT, null, null);
            writer.append("r1", "a", EventType.NODE_PASSED, 1,
                    com.assessment.orchestrator.journal.Actor.AGENT,
                    "{\"nodeId\":\"a\",\"kind\":\"code\",\"path\":\"p\",\"contentHash\":\"h\"}", null);
        }

        Map<String, AtomicInteger> callCounts = new ConcurrentHashMap<>();
        callCounts.put("a", new AtomicInteger());
        callCounts.put("b", new AtomicInteger());
        Agent agent = agent((node, ctx) -> {
            callCounts.get(node.id()).incrementAndGet();
            return passing(node.id());
        });
        Dag dag = new Dag("s", Map.of(
                "a", node("a", Set.of()),
                "b", node("b", Set.of())
        ));

        WorkflowRun run;
        try (JournalWriter writer = new JournalWriter(journalPath)) {
            Executor executor = newExecutor(dag, Map.of(AgentType.IMPLEMENTATION, agent), Map.of(), writer,
                    tempDir.resolve("stop.flag"));
            run = executor.run("r1", "scenario");
        }

        assertEquals(0, callCounts.get("a").get());
        assertEquals(1, callCounts.get("b").get());
        assertEquals(NodeStatus.PASSED, run.executions().get("a").status());
        assertEquals(NodeStatus.PASSED, run.executions().get("b").status());
        assertEquals(RunStatus.COMPLETED, run.status());
    }

    // ---------- gates ----------

    @Test
    void run_whenEntryGateBlocks_preventsNodeFromExecuting() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        Agent agent = agent((node, ctx) -> {
            calls.incrementAndGet();
            return passing(node.id());
        });
        Gate blocking = (node, ctx) -> new GateResult(false, "ENTRY-1", "blocked");
        Dag dag = new Dag("s", Map.of("a", node("a", Set.of(), List.of("ENTRY-1"), List.of(), 1)));

        WorkflowRun run = runWithFreshJournal(dag, Map.of(AgentType.IMPLEMENTATION, agent),
                Map.of("ENTRY-1", blocking));

        assertEquals(0, calls.get());
        assertEquals(NodeStatus.BLOCKED, run.executions().get("a").status());

        List<AuditEvent> events = new JournalReader(tempDir.resolve("run.jsonl")).readAll();
        assertTrue(events.stream().anyMatch(e -> e.type() == EventType.GATE_ENTRY_BLOCKED));
    }

    @Test
    void run_whenExitGateBlocks_failsNodeAndTriggersRetryPolicy() throws IOException {
        AtomicInteger calls = new AtomicInteger();
        Agent agent = agent((node, ctx) -> {
            calls.incrementAndGet();
            return passing(node.id());
        });
        Gate blocking = (node, ctx) -> new GateResult(false, "EXIT-1", "quality check failed");
        Dag dag = new Dag("s", Map.of("a", node("a", Set.of(), List.of(), List.of("EXIT-1"), 2)));

        WorkflowRun run = runWithFreshJournal(dag, Map.of(AgentType.IMPLEMENTATION, agent),
                Map.of("EXIT-1", blocking));

        assertEquals(2, calls.get());
        assertEquals(NodeStatus.FAILED, run.executions().get("a").status());

        List<AuditEvent> events = new JournalReader(tempDir.resolve("run.jsonl")).readAll();
        long failedCount = events.stream().filter(e -> e.type() == EventType.NODE_FAILED).count();
        assertEquals(2, failedCount);
    }

    @Test
    void run_whenUpstreamNodeIsBlocked_downstreamDependentNeverBecomesReady() throws IOException {
        AtomicInteger bCalls = new AtomicInteger();
        Agent agent = agent((node, ctx) -> {
            if (node.id().equals("b")) {
                bCalls.incrementAndGet();
            }
            return passing(node.id());
        });
        Gate blocking = (node, ctx) -> new GateResult(false, "ENTRY-1", "blocked");
        Dag dag = new Dag("s", Map.of(
                "a", node("a", Set.of(), List.of("ENTRY-1"), List.of(), 1),
                "b", node("b", Set.of("a"))
        ));

        WorkflowRun run = runWithFreshJournal(dag, Map.of(AgentType.IMPLEMENTATION, agent),
                Map.of("ENTRY-1", blocking));

        assertEquals(0, bCalls.get());
        assertNull(run.executions().get("b"));
        assertFalse(run.executions().containsKey("b"));
    }

    // ---------- policy wiring ----------

    @Test
    void run_whenAgentOutputContainsHardcodedCredential_failsNodeViaPolicyBlock() throws IOException {
        Path generatedRoot = tempDir.resolve("generated");
        Path artifactFile = generatedRoot.resolve("src/main/java/Foo.java");
        Files.createDirectories(artifactFile.getParent());
        Files.writeString(artifactFile, "String password = \"hunter2\";\n");
        PolicyEngine policyEngine = PolicyEngine.loadFromYaml(
                Path.of("src", "main", "resources", "policies.yaml"), generatedRoot);
        AtomicInteger calls = new AtomicInteger();
        Agent agent = agent((node, ctx) -> {
            calls.incrementAndGet();
            return new AgentResult(true,
                    List.of(new Artifact("a", "code", "generated/src/main/java/Foo.java", "hash")),
                    List.of(), List.of(), "rawOutput is irrelevant now");
        });
        Dag dag = new Dag("s", Map.of("a", node("a", Set.of(), List.of(), List.of(), 1)));

        WorkflowRun run = runWithFreshJournal(dag, Map.of(AgentType.IMPLEMENTATION, agent), Map.of(), policyEngine);

        assertEquals(1, calls.get());
        assertEquals(NodeStatus.FAILED, run.executions().get("a").status());

        List<AuditEvent> events = new JournalReader(tempDir.resolve("run.jsonl")).readAll();
        assertTrue(events.stream().anyMatch(e -> e.type() == EventType.POLICY_VIOLATION
                && e.detail() != null && e.detail().contains("SEC-001")));
    }

    @Test
    void run_whenAgentArtifactPathIsOutsideGenerated_failsNodeViaPolicyBlock() throws IOException {
        Path generatedRoot = tempDir.resolve("generated");
        PolicyEngine policyEngine = PolicyEngine.loadFromYaml(
                Path.of("src", "main", "resources", "policies.yaml"), generatedRoot);
        AtomicInteger calls = new AtomicInteger();
        Agent agent = agent((node, ctx) -> {
            calls.incrementAndGet();
            // Reproduces the incident: an agent writing straight into the real,
            // compiled target-app/ tree instead of the generated/ run-artifact directory.
            return new AgentResult(true,
                    List.of(new Artifact("a", "code", "target-app/src/main/java/Rogue.java", "hash")),
                    List.of(), List.of(), "rawOutput is irrelevant now");
        });
        Dag dag = new Dag("s", Map.of("a", node("a", Set.of(), List.of(), List.of(), 1)));

        WorkflowRun run = runWithFreshJournal(dag, Map.of(AgentType.IMPLEMENTATION, agent), Map.of(), policyEngine);

        assertEquals(1, calls.get());
        assertEquals(NodeStatus.FAILED, run.executions().get("a").status());

        List<AuditEvent> events = new JournalReader(tempDir.resolve("run.jsonl")).readAll();
        assertTrue(events.stream().anyMatch(e -> e.type() == EventType.POLICY_VIOLATION
                && e.detail() != null && e.detail().contains("CHG-002")));
    }

    @Test
    void run_whenRequirementsAgentArtifactPathIsOutsideGenerated_failsNodeViaPolicyBlock() throws IOException {
        // CHG-002 must cover doc-writing agents too, not just IMPLEMENTATION/TEST —
        // Requirements/Architecture/ReleaseReadiness used to write into target-app/
        // directly; they now must be contained to generated/<runId>/ exactly like
        // the other three.
        Path generatedRoot = tempDir.resolve("generated");
        PolicyEngine policyEngine = PolicyEngine.loadFromYaml(
                Path.of("src", "main", "resources", "policies.yaml"), generatedRoot);
        AtomicInteger calls = new AtomicInteger();
        Agent agent = agent((node, ctx) -> {
            calls.incrementAndGet();
            return new AgentResult(true,
                    List.of(new Artifact("a", "code", "target-app/docs/requirements.md", "hash")),
                    List.of(), List.of(), "rawOutput is irrelevant now");
        });
        Node requirementsNode = new Node("a", AgentType.REQUIREMENTS, Set.of(), List.of(), List.of(),
                new RetryPolicy(1, 0L, true), false, ImpactLevel.LOW);
        Dag dag = new Dag("s", Map.of("a", requirementsNode));

        WorkflowRun run =
                runWithFreshJournal(dag, Map.of(AgentType.REQUIREMENTS, agent), Map.of(), policyEngine);

        assertEquals(1, calls.get());
        assertEquals(NodeStatus.FAILED, run.executions().get("a").status());

        List<AuditEvent> events = new JournalReader(tempDir.resolve("run.jsonl")).readAll();
        assertTrue(events.stream().anyMatch(e -> e.type() == EventType.POLICY_VIOLATION
                && e.detail() != null && e.detail().contains("CHG-002")));
    }

    @Test
    void run_whenPolicyRequiresApproval_parksRunRatherThanFailingNode() throws IOException {
        PolicyRule schemaChange = new PolicyRule("CHG-001", "CHANGE_CONTROL", "Schema changes require approval",
                List.of(AgentType.IMPLEMENTATION), "**/entity/**", "PATH_TOUCHED", null,
                null, null, null, null, Severity.REQUIRE_APPROVAL, "human reviews schema delta");
        PolicyEngine policyEngine = new PolicyEngine(List.of(schemaChange));
        AtomicInteger calls = new AtomicInteger();
        Agent agent = agent((node, ctx) -> {
            calls.incrementAndGet();
            return new AgentResult(true,
                    List.of(new Artifact("a", "code", "target-app/entity/ShortUrl.java", "hash")),
                    List.of(), List.of(), "class ShortUrl {}");
        });
        Dag dag = new Dag("s", Map.of("a", node("a", Set.of(), List.of(), List.of(), 1)));

        WorkflowRun run = runWithFreshJournal(dag, Map.of(AgentType.IMPLEMENTATION, agent), Map.of(), policyEngine);

        assertEquals(1, calls.get());
        assertEquals(RunStatus.AWAITING_APPROVAL, run.status());
        assertEquals(NodeStatus.BLOCKED, run.executions().get("a").status());

        List<AuditEvent> events = new JournalReader(tempDir.resolve("run.jsonl")).readAll();
        assertTrue(events.stream().noneMatch(e -> e.type() == EventType.NODE_FAILED));
        assertTrue(events.stream().anyMatch(e -> e.type() == EventType.APPROVAL_REQUESTED));
    }

    @Test
    void run_whenNodeRequiresApprovalAndTripsPolicyApproval_needsTwoDistinctApprovalsThenProceeds()
            throws IOException {
        PolicyRule schemaChange = new PolicyRule("CHG-001", "CHANGE_CONTROL", "Schema changes require approval",
                List.of(AgentType.IMPLEMENTATION), "**/entity/**", "PATH_TOUCHED", null,
                null, null, null, null, Severity.REQUIRE_APPROVAL, "human reviews schema delta");
        PolicyEngine policyEngine = new PolicyEngine(List.of(schemaChange));
        AtomicInteger calls = new AtomicInteger();
        Agent agent = agent((node, ctx) -> {
            calls.incrementAndGet();
            return new AgentResult(true,
                    List.of(new Artifact("a", "code", "target-app/entity/ShortUrl.java", "hash")),
                    List.of(), List.of(), "class ShortUrl {}");
        });
        Node requiresApprovalNode = new Node("a", AgentType.IMPLEMENTATION, Set.of(), List.of(), List.of(),
                new RetryPolicy(3, 0L, true), true, ImpactLevel.HIGH);
        Dag dag = new Dag("s", Map.of("a", requiresApprovalNode));
        Path journalPath = tempDir.resolve("run.jsonl");
        Path stopFlag = tempDir.resolve("stop.flag");
        Map<AgentType, Agent> agents = Map.of(AgentType.IMPLEMENTATION, agent);

        // 1st run: parks on the NODE-level pre-check — the agent never runs.
        WorkflowRun run1;
        try (JournalWriter writer = new JournalWriter(journalPath)) {
            run1 = newExecutor(dag, agents, Map.of(), policyEngine, writer, stopFlag).run("r1", "scenario");
        }
        assertEquals(RunStatus.AWAITING_APPROVAL, run1.status());
        assertEquals(0, calls.get());

        try (JournalWriter writer = new JournalWriter(journalPath)) {
            writer.append("r1", "a", EventType.APPROVAL_GRANTED, 0, Actor.HUMAN, "{\"scope\":\"NODE\"}", null);
        }

        // 2nd run (resume): the node-level check now passes, the agent runs, trips
        // CHG-001, and parks again — this time POLICY-scoped, for that specific rule.
        WorkflowRun run2;
        try (JournalWriter writer = new JournalWriter(journalPath)) {
            run2 = newExecutor(dag, agents, Map.of(), policyEngine, writer, stopFlag).run("r1", "scenario");
        }
        assertEquals(RunStatus.AWAITING_APPROVAL, run2.status());
        assertEquals(1, calls.get());

        try (JournalWriter writer = new JournalWriter(journalPath)) {
            writer.append("r1", "a", EventType.APPROVAL_GRANTED, 0, Actor.HUMAN,
                    "{\"scope\":\"POLICY\",\"ruleId\":\"CHG-001\"}", null);
        }

        // 3rd run (resume): both approvals are now satisfied — proceeds to completion
        // rather than re-parking on the same already-granted rule.
        WorkflowRun run3;
        try (JournalWriter writer = new JournalWriter(journalPath)) {
            run3 = newExecutor(dag, agents, Map.of(), policyEngine, writer, stopFlag).run("r1", "scenario");
        }
        assertEquals(RunStatus.COMPLETED, run3.status());
        assertEquals(NodeStatus.PASSED, run3.executions().get("a").status());
        assertEquals(2, calls.get());

        List<AuditEvent> events = new JournalReader(journalPath).readAll();
        long nodeScopeRequests = events.stream()
                .filter(e -> e.type() == EventType.APPROVAL_REQUESTED)
                .filter(e -> e.detail() != null && e.detail().contains("\"scope\":\"NODE\""))
                .count();
        long policyScopeRequests = events.stream()
                .filter(e -> e.type() == EventType.APPROVAL_REQUESTED)
                .filter(e -> e.detail() != null && e.detail().contains("\"scope\":\"POLICY\""))
                .count();
        assertEquals(1, nodeScopeRequests);
        assertEquals(1, policyScopeRequests);
    }
}
