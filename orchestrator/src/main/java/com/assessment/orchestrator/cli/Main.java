package com.assessment.orchestrator.cli;

import com.assessment.orchestrator.OrchestrationException;
import com.assessment.orchestrator.agent.Agent;
import com.assessment.orchestrator.agent.JournalingLlmCallListener;
import com.assessment.orchestrator.agent.agents.ArchitectureAgent;
import com.assessment.orchestrator.agent.agents.ImplementationAgent;
import com.assessment.orchestrator.agent.agents.ReleaseReadinessAgent;
import com.assessment.orchestrator.agent.agents.RequirementsAgent;
import com.assessment.orchestrator.agent.agents.TestAgent;
import com.assessment.orchestrator.engine.Executor;
import com.assessment.orchestrator.engine.GateRegistry;
import com.assessment.orchestrator.gate.ApprovalGate;
import com.assessment.orchestrator.gate.EntryGate;
import com.assessment.orchestrator.gate.ExitGate;
import com.assessment.orchestrator.gate.Gate;
import com.assessment.orchestrator.graph.AgentType;
import com.assessment.orchestrator.journal.Actor;
import com.assessment.orchestrator.journal.AuditEvent;
import com.assessment.orchestrator.journal.EventType;
import com.assessment.orchestrator.journal.JournalReader;
import com.assessment.orchestrator.journal.JournalWriter;
import com.assessment.orchestrator.journal.StateFolder;
import com.assessment.orchestrator.llm.CachedFallbackClient;
import com.assessment.orchestrator.llm.ClaudeClient;
import com.assessment.orchestrator.llm.LlmCallListener;
import com.assessment.orchestrator.llm.LlmClient;
import com.assessment.orchestrator.metrics.MetricsCollector;
import com.assessment.orchestrator.metrics.RunMetrics;
import com.assessment.orchestrator.policy.PolicyEngine;
import com.assessment.orchestrator.state.Decision;
import com.assessment.orchestrator.state.RunStatus;
import com.assessment.orchestrator.state.WorkflowRun;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * DESIGN.md §7. The only class in {@code orchestrator/} allowed to use
 * {@code System.out} — everything else returns values or emits audit
 * events. Catches {@link OrchestrationException} at the top level.
 *
 * <p>Resource paths ({@code src/main/resources/...}) are resolved relative
 * to the current working directory rather than the classpath — this project
 * has no packaging/distribution step, only {@code ./gradlew :orchestrator:run},
 * so that is the one place these files are guaranteed to be found.
 */
public final class Main {

    private static final String USAGE = """
            Usage: orchestrator <command> [options]

            Commands:
              run     --scenario <id>                              start a fresh run
              resume  --run <runId>                                 replay journal, continue
              approve --run <runId> --node <id> [--answer "..."] [--deny --reason "..."]
              metrics --run <runId>                                 print RunMetrics
              replay  --run <runId> [--to-seq N]                    print the journal, human-readable
              lineage --run <runId> --decision <id>                 print the derivedFrom chain
            """;

    private static final Path SCENARIOS_DIR = Path.of("src", "main", "resources", "scenarios");
    private static final Path POLICIES_YAML = Path.of("src", "main", "resources", "policies.yaml");
    private static final Path RUNS_DIR = Path.of("runs");
    private static final Path TARGET_APP_ROOT = Path.of("target-app");
    private static final Path CACHE_DIR = Path.of("cache");

    private Main() {
    }

    public static void main(String[] args) {
        System.exit(run(args, System.out));
    }

    /** Testable entry point — {@link #main} just forwards to this and calls {@code System.exit}. */
    public static int run(String[] args, PrintStream out) {
        if (args.length == 0) {
            out.println(USAGE);
            return 1;
        }
        String command = args[0];
        Map<String, String> options = parseOptions(args);
        try {
            return switch (command) {
                case "run" -> cmdRun(options, out);
                case "resume" -> cmdResume(options, out);
                case "approve" -> cmdApprove(options, out);
                case "metrics" -> cmdMetrics(options, out);
                case "replay" -> cmdReplay(options, out);
                case "lineage" -> cmdLineage(options, out);
                default -> {
                    out.println("Unknown command: " + command);
                    out.println(USAGE);
                    yield 1;
                }
            };
        } catch (OrchestrationException e) {
            out.println("Error: " + e.getMessage());
            return 1;
        }
    }

    // ---------- run / resume ----------

    private static int cmdRun(Map<String, String> options, PrintStream out) {
        String scenarioId = require(options, "scenario");
        String runId = UUID.randomUUID().toString();
        ScenarioLoader.ScenarioDefinition scenario =
                new ScenarioLoader().load(SCENARIOS_DIR.resolve(scenarioId + ".yaml"));
        out.println("Starting run " + runId + " (scenario: " + scenario.scenarioId() + ")");
        return executeRun(runId, scenario, out);
    }

    private static int cmdResume(Map<String, String> options, PrintStream out) {
        String runId = require(options, "run");
        List<AuditEvent> history = new JournalReader(runJournalPath(runId)).readAll();
        WorkflowRun folded = new StateFolder().fold(history);
        if (folded.scenarioId() == null) {
            throw new OrchestrationException("Cannot resume run " + runId + ": no scenarioId recorded in journal");
        }
        ScenarioLoader.ScenarioDefinition scenario =
                new ScenarioLoader().load(SCENARIOS_DIR.resolve(folded.scenarioId() + ".yaml"));
        out.println("Resuming run " + runId + " (scenario: " + scenario.scenarioId() + ")");
        return executeRun(runId, scenario, out);
    }

    private static int executeRun(String runId, ScenarioLoader.ScenarioDefinition scenario, PrintStream out) {
        Path runDir = RUNS_DIR.resolve(runId);
        Path journalPath = runDir.resolve("run.jsonl");
        Path stopFlagPath = runDir.resolve("stop.flag");
        try {
            Files.createDirectories(runDir);
        } catch (IOException e) {
            throw new OrchestrationException("Failed to create run directory " + runDir, e);
        }

        try (JournalWriter writer = new JournalWriter(journalPath)) {
            JournalReader reader = new JournalReader(journalPath);

            // Journal the run as started before anything that can fail to construct —
            // an operator told "Starting run <id>" must find that run in the journal,
            // even if it never gets past building the LLM client. Guarded so resume
            // (whose journal already has RUN_STARTED) doesn't duplicate it.
            if (reader.readAll().isEmpty()) {
                writer.append(runId, null, EventType.RUN_STARTED, 0, Actor.SYSTEM,
                        runStartedDetail(scenario.scenarioId()), null);
            }

            try {
                LlmCallListener listener = new JournalingLlmCallListener(writer, runId);
                LlmClient llmClient = new CachedFallbackClient(new ClaudeClient(), CACHE_DIR, listener);

                Map<AgentType, Agent> agents = Map.of(
                        AgentType.REQUIREMENTS,
                        new RequirementsAgent(llmClient, TARGET_APP_ROOT, scenario.requirement()),
                        AgentType.ARCHITECTURE, new ArchitectureAgent(llmClient, TARGET_APP_ROOT),
                        AgentType.IMPLEMENTATION, new ImplementationAgent(llmClient, TARGET_APP_ROOT),
                        AgentType.TEST, new TestAgent(llmClient, TARGET_APP_ROOT),
                        AgentType.RELEASE_READINESS, new ReleaseReadinessAgent(llmClient, TARGET_APP_ROOT));

                Map<String, Gate> gates = Map.of(
                        EntryGate.RULE_ID, new EntryGate(),
                        ExitGate.RULE_ID, new ExitGate(),
                        ApprovalGate.RULE_ID, new ApprovalGate());
                GateRegistry gateRegistry = new GateRegistry(gates);

                PolicyEngine policyEngine = PolicyEngine.loadFromYaml(POLICIES_YAML);

                Executor executor = new Executor(
                        scenario.dag(), writer, reader, gateRegistry, agents, policyEngine, stopFlagPath);

                WorkflowRun result = executor.run(runId, scenario.scenarioId());
                printSummary(reader, result, out);
                return exitCodeFor(result.status());
            } catch (OrchestrationException e) {
                writer.append(runId, null, EventType.RUN_FAILED, 0, Actor.SYSTEM, e.getMessage(), null);
                out.println("RUN_FAILED: " + e.getMessage());
                return 1;
            }
        } catch (IOException e) {
            throw new OrchestrationException("Failed to open journal at " + journalPath, e);
        }
    }

    private static String runStartedDetail(String scenarioId) {
        return toJson(Map.of("scenarioId", scenarioId));
    }

    private static int exitCodeFor(RunStatus status) {
        return switch (status) {
            case COMPLETED -> 0;
            case AWAITING_APPROVAL -> 2;
            case FAILED, STOPPED, RUNNING -> 1;
        };
    }

    // ---------- approve ----------

    private static int cmdApprove(Map<String, String> options, PrintStream out) {
        String runId = require(options, "run");
        String nodeId = require(options, "node");
        Path journalPath = runJournalPath(runId);

        try (JournalWriter writer = new JournalWriter(journalPath)) {
            if (options.containsKey("deny")) {
                String reason = options.getOrDefault("reason", "");
                writer.append(runId, nodeId, EventType.APPROVAL_DENIED, 0, Actor.HUMAN, reason, null);
                out.println("Denied approval for node '" + nodeId + "' (run " + runId + "): " + reason);
            } else {
                String answer = options.get("answer");
                String detail = answer == null ? null : toJson(Map.of("answer", answer));
                writer.append(runId, nodeId, EventType.APPROVAL_GRANTED, 0, Actor.HUMAN, detail, null);
                out.println("Approved node '" + nodeId + "' (run " + runId + ")"
                        + (answer != null ? " — answer recorded for the next resume" : ""));
            }
            return 0;
        } catch (IOException e) {
            throw new OrchestrationException("Failed to open journal at " + journalPath, e);
        }
    }

    // ---------- metrics ----------

    private static int cmdMetrics(Map<String, String> options, PrintStream out) {
        String runId = require(options, "run");
        List<AuditEvent> events = new JournalReader(runJournalPath(runId)).readAll();
        RunMetrics metrics = new MetricsCollector().collect(events);

        out.println("Metrics for run " + runId + ":");
        out.printf("  successRate:      %.1f%%%n", metrics.successRate() * 100);
        out.println("  retryCount:       " + metrics.retryCount());
        out.println("  rollbackCount:    " + metrics.rollbackCount());
        out.println("  mttr:             " + metrics.mttr());
        out.println("  endToEndLatency:  " + metrics.endToEndLatency());
        out.println("  approvalCount:    " + metrics.approvalCount());
        out.println("  policyViolations: " + metrics.policyViolations());
        return 0;
    }

    // ---------- replay ----------

    private static int cmdReplay(Map<String, String> options, PrintStream out) {
        String runId = require(options, "run");
        List<AuditEvent> events = new JournalReader(runJournalPath(runId)).readAll();
        if (options.containsKey("to-seq")) {
            long toSeq = Long.parseLong(options.get("to-seq"));
            events = events.stream().filter(e -> e.seq() <= toSeq).toList();
        }
        for (AuditEvent event : events) {
            out.println(renderEvent(event));
        }
        return 0;
    }

    // ---------- lineage ----------

    private static int cmdLineage(Map<String, String> options, PrintStream out) {
        String runId = require(options, "run");
        String decisionId = require(options, "decision");
        Map<String, Decision> decisionsById = loadDecisions(runId);

        Decision root = decisionsById.get(decisionId);
        if (root == null) {
            out.println("No decision found with id '" + decisionId + "' in run " + runId);
            return 1;
        }
        printLineage(root, decisionsById, 0, new HashSet<>(), out);
        return 0;
    }

    private static Map<String, Decision> loadDecisions(String runId) {
        ObjectMapper mapper = new ObjectMapper();
        Map<String, Decision> decisionsById = new LinkedHashMap<>();
        for (AuditEvent event : new JournalReader(runJournalPath(runId)).readAll()) {
            if (event.type() == EventType.DECISION_RECORDED && event.detail() != null) {
                try {
                    Decision decision = mapper.readValue(event.detail(), Decision.class);
                    decisionsById.put(decision.decisionId(), decision);
                } catch (IOException e) {
                    throw new OrchestrationException("Malformed DECISION_RECORDED payload in run " + runId, e);
                }
            }
        }
        return decisionsById;
    }

    private static void printLineage(Decision decision, Map<String, Decision> byId, int depth,
                                      Set<String> visited, PrintStream out) {
        String indent = "  ".repeat(depth);
        out.println(indent + decision.decisionId() + " [" + decision.nodeId() + "] " + decision.question()
                + " -> " + decision.choice() + " (" + decision.rationale() + ")");
        if (!visited.add(decision.decisionId())) {
            out.println(indent + "  (cycle detected, stopping)");
            return;
        }
        for (String upstreamId : decision.derivedFrom()) {
            Decision upstream = byId.get(upstreamId);
            if (upstream == null) {
                out.println(indent + "  <- " + upstreamId + " (not found in journal)");
            } else {
                printLineage(upstream, byId, depth + 1, visited, out);
            }
        }
    }

    // ---------- shared rendering ----------

    private static void printSummary(JournalReader reader, WorkflowRun result, PrintStream out) {
        out.println();
        out.println("=== Run " + result.runId() + " (" + result.scenarioId() + ") : " + result.status() + " ===");
        for (AuditEvent event : reader.readAll()) {
            out.println(renderEvent(event));
        }
        out.println();
        out.println("Final node statuses:");
        result.executions().forEach((nodeId, execution) -> out.println("  " + nodeId + ": " + execution.status()));
    }

    private static String renderEvent(AuditEvent event) {
        StringBuilder line = new StringBuilder();
        line.append('[').append(event.seq()).append("] ").append(event.ts()).append("  ").append(event.type());
        if (event.nodeId() != null) {
            line.append("  node=").append(event.nodeId());
        }
        if (event.attempt() > 0) {
            line.append(" attempt=").append(event.attempt());
        }
        line.append("  actor=").append(event.actor());
        if (event.detail() != null && !event.detail().isBlank()) {
            line.append("\n      ").append(event.detail());
        }
        return line.toString();
    }

    // ---------- option parsing / small helpers ----------

    private static Map<String, String> parseOptions(String[] args) {
        Map<String, String> options = new LinkedHashMap<>();
        for (int i = 1; i < args.length; i++) {
            String arg = args[i];
            if (!arg.startsWith("--")) {
                continue;
            }
            String key = arg.substring(2);
            if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                options.put(key, args[i + 1]);
                i++;
            } else {
                options.put(key, "true");
            }
        }
        return options;
    }

    private static String require(Map<String, String> options, String key) {
        String value = options.get(key);
        if (value == null) {
            throw new OrchestrationException("Missing required option --" + key);
        }
        return value;
    }

    private static Path runJournalPath(String runId) {
        return RUNS_DIR.resolve(runId).resolve("run.jsonl");
    }

    private static String toJson(Object value) {
        try {
            return new ObjectMapper().writeValueAsString(value);
        } catch (IOException e) {
            throw new OrchestrationException("Failed to serialize CLI payload", e);
        }
    }
}
