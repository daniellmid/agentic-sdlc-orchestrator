# Agentic SDLC Orchestrator — Design Spec

**Status:** locked for build. Day 2 evening → Day 3.
**Target app:** URL shortener (Java 21 / Spring Boot 3.x).
**Orchestrator:** plain Java 21, single Gradle module, no Spring, no JPA.

---

## 0. Core architectural decision

**State is derived by replaying an append-only event journal.**

The orchestrator never mutates a persisted state object. It appends `AuditEvent`
records to `runs/<runId>/run.jsonl` and rebuilds `WorkflowRun` by folding over
that log. Everything else falls out of this:

| Requirement (§4.4) | How the journal satisfies it |
|---|---|
| Audit-grade traceability | The journal *is* the audit trail |
| Stateful, non-linear execution | Resume = replay + continue |
| Human approval checkpoints | Park (persist + exit), resume on approval |
| Rollback | Replay to sequence N, discard the tail |
| Decision lineage | `DECISION_RECORDED` events carry `derivedFrom` |
| Reliability metrics | Aggregations over event types |

Trade-off to state explicitly in the write-up: replay cost grows linearly with
run length. Acceptable at prototype scale; production would snapshot every N
events. Say this out loud — naming the limit scores better than hiding it.

---

## 1. Package layout

Single Gradle module. Packages, not modules.

```
com.assessment.orchestrator
├── graph/        Dag, Node, Edge, TopologicalPlanner
├── state/        WorkflowRun, NodeExecution, RunStatus, NodeStatus,
│                 RunContext, Artifact, Decision
├── journal/      AuditEvent, EventType, Actor, JournalWriter, JournalReader, StateFolder
├── engine/       Executor, ReplanDetector, GateRegistry
├── gate/         Gate, EntryGate, ExitGate, GateResult, ApprovalGate
├── policy/       PolicyRule, PolicyEngine, rules/*
├── agent/        Agent, AgentResult, agents/*
├── llm/          LlmClient, ClaudeClient, CachedFallbackClient
├── metrics/      MetricsCollector, RunMetrics
└── cli/          Main (run | resume | approve | metrics | replay)
```

**Dependency direction — strictly one-way, no cycles:**

```
graph/   -> nothing
state/   -> graph/
journal/ -> state/, graph/
gate/    -> state/, graph/
policy/  -> state/
agent/   -> state/, graph/, llm/
engine/  -> everything above
cli/     -> engine/
```

`state/` must not import `journal/` or `engine/`.
`journal/` must not import `engine/`.

---

## 2. Domain model

### 2.1 Graph

```java
record Node(
    String id,
    AgentType type,
    Set<String> dependsOn,
    List<String> entryGates,
    List<String> exitGates,
    RetryPolicy retryPolicy,
    boolean requiresApproval,
    ImpactLevel impactLevel        // LOW | MEDIUM | HIGH
) {}

record Edge(String from, String to) {}

record Dag(String scenarioId, Map<String, Node> nodes) {
    List<Set<String>> executionLevels();  // topological sort -> parallel batches
    void validateAcyclic();               // fail fast at load
}

record RetryPolicy(int maxAttempts, long backoffMs, boolean rollbackOnExhaustion) {}
```

`executionLevels()` returns a list of sets. Each set runs in parallel; the
executor joins the whole set before advancing. That is your fan-out / join
barrier, and it is what makes the graph non-linear rather than a task chain.

### 2.2 Run state (derived, never persisted directly)

```java
enum RunStatus { RUNNING, AWAITING_APPROVAL, FAILED, COMPLETED, STOPPED }
enum NodeStatus { PENDING, RUNNING, PASSED, FAILED, BLOCKED, SKIPPED, ROLLED_BACK, STALE }

final class WorkflowRun {
    String runId;
    String scenarioId;
    RunStatus status;
    Dag graph;
    Map<String, NodeExecution> executions;
    RunContext context;
}

record NodeExecution(
    String nodeId, int attempt, NodeStatus status,
    Instant startedAt, Instant endedAt,
    String inputHash, String outputRef
) {}
```

### 2.3 Cross-stage context and decision lineage

```java
final class RunContext {
    Map<String, Artifact> artifacts;   // nodeId -> what it produced
    List<Decision> decisions;
}

record Artifact(String nodeId, String kind, String path, String contentHash) {}

record Decision(
    String decisionId,
    String nodeId,
    String question,
    String choice,
    String rationale,
    List<String> derivedFrom        // upstream decisionIds — this is the lineage
) {}
```

`derivedFrom` is the differentiator. When the Implementation agent picks Base62
over UUID, it cites the Architecture agent's decision that cited the Requirements
agent's decision. Render that chain in the demo — it is the single clearest
evidence of "preserve cross-stage context and decision lineage."

### 2.4 Journal

```java
record AuditEvent(
    long seq, String runId, Instant ts,
    String nodeId, EventType type, int attempt,
    Actor actor,                    // AGENT | HUMAN | SYSTEM
    String detail, String payloadHash
) {}

enum EventType {
    RUN_STARTED, NODE_READY, NODE_STARTED, NODE_PASSED, NODE_FAILED,
    GATE_ENTRY_PASSED, GATE_ENTRY_BLOCKED, GATE_EXIT_PASSED, GATE_EXIT_BLOCKED,
    POLICY_VIOLATION, RETRY_SCHEDULED, ROLLBACK_STARTED, ROLLBACK_COMPLETED,
    APPROVAL_REQUESTED, APPROVAL_GRANTED, APPROVAL_DENIED,
    DECISION_RECORDED, REPLAN_TRIGGERED, NODE_MARKED_STALE,
    SAFE_STOP, RUN_COMPLETED, RUN_FAILED
}
```

One JSON object per line. Never rewritten. `StateFolder.fold(List<AuditEvent>)`
returns a `WorkflowRun`.

---

## 3. Executor loop

```
load Dag; validateAcyclic()
replay journal -> WorkflowRun (empty for a fresh run)
loop:
    ready = nodes where all dependsOn are PASSED, and status in {PENDING, STALE}
    if ready empty and no node RUNNING -> COMPLETED or FAILED; exit
    for each node in ready, in parallel:
        if node.requiresApproval and not already approved:
            emit APPROVAL_REQUESTED; mark BLOCKED
            set run AWAITING_APPROVAL; persist; return from process
        entryGates -> if any blocks: emit GATE_ENTRY_BLOCKED, mark BLOCKED
        snapshot(context)
        attempt = 1
        do:
            emit NODE_STARTED
            result = agent.execute(node, context)
            exitGates + policyEngine.evaluate(result)
            if pass: emit NODE_PASSED; write artifact; break
            else: emit NODE_FAILED
                  if attempt < maxAttempts: emit RETRY_SCHEDULED; backoff; attempt++
                  else: rollback(snapshot); emit ROLLBACK_COMPLETED; mark FAILED
        while attempt <= maxAttempts
    join barrier — wait for the whole level
    ReplanDetector: for each node just PASSED, compare outputHash to prior run's
        hash. If changed, mark all transitive downstream nodes STALE and emit
        REPLAN_TRIGGERED + NODE_MARKED_STALE.
```

Java 21: use `ExecutorService` with a virtual-thread factory
(`Executors.newVirtualThreadPerTaskExecutor()`) and `invokeAll` for the barrier.
Mention virtual threads in the write-up — it is a cheap, current Java signal.

**Safe-stop:** a `stop.flag` file in the run directory, checked at the top of each
level. Present, and the executor emits `SAFE_STOP` and exits cleanly at the
barrier rather than mid-node.

---

## 4. Gates and policy

```java
interface Gate { GateResult check(Node node, RunContext ctx); }
record GateResult(boolean passed, String ruleId, String message) {}
```

Entry gates verify preconditions (required upstream artifacts exist, schema
valid). Exit gates verify output quality (tests present, coverage threshold,
OpenAPI parses, no TODO markers in generated code).

Policy rules load from `policies.yaml` as **data**, not `if` statements — a
reviewer will look for this specifically.

```yaml
rules:
  - id: SEC-001
    description: No hardcoded credentials in generated source
    appliesTo: [IMPLEMENTATION]
    type: REGEX_DENY
    pattern: "(?i)(password|secret|api[_-]?key)\\s*=\\s*[\"'][^\"']+[\"']"
    severity: BLOCK
  - id: CHG-002
    description: Schema changes require human approval
    appliesTo: [IMPLEMENTATION]
    type: PATH_TOUCHED
    pattern: "**/schema/**"
    severity: REQUIRE_APPROVAL
  - id: QUA-003
    description: Every endpoint needs a test
    appliesTo: [TEST]
    type: COVERAGE_MIN
    threshold: 0.80
    severity: BLOCK
```

Severities: `BLOCK` | `REQUIRE_APPROVAL` | `WARN`. `REQUIRE_APPROVAL` is the good
one — it converts a policy hit into a human checkpoint at runtime, which is
"controlled autonomy" demonstrated rather than asserted.

---

## 5. Agents

```java
interface Agent {
    AgentType type();
    AgentResult execute(Node node, RunContext ctx);
}

record AgentResult(
    boolean success,
    List<Artifact> artifacts,
    List<Decision> decisions,
    List<String> ambiguities,      // RequirementsAgent populates; drives the ambiguous scenario
    String rawOutput
) {}
```

Five agents (Docs folded into ReleaseReadiness):

| Agent | Consumes | Produces |
|---|---|---|
| `RequirementsAgent` | raw requirement text | normalized spec, ambiguity list, assumptions |
| `ArchitectureAgent` | normalized spec | component design, OpenAPI spec, ADRs |
| `ImplementationAgent` | design + OpenAPI | Java source into `target-app/` |
| `TestAgent` | source + spec | JUnit unit + integration tests, coverage report |
| `ReleaseReadinessAgent` | everything | README, risk register, release checklist |

### LLM client — hybrid with fallback

```java
interface LlmClient { String complete(String system, String user); }

final class CachedFallbackClient implements LlmClient {
    // 1. cache hit on hash(system+user) -> return cached
    // 2. else call ClaudeClient with bounded retry
    // 3. on failure -> replay cached response, emit a WARN-level audit event
}
```

Cache under `cache/<sha256>.json`. Commit the cache. The demo then runs offline
with zero API key and still exercises the real code path — and the fallback
itself is a live demonstration of §4.4's "bounded retries, fallback."

---

## 6. Metrics (pure aggregation over the journal)

```java
record RunMetrics(
    double successRate,        // NODE_PASSED / (NODE_PASSED + NODE_FAILED)
    int retryCount,            // count RETRY_SCHEDULED
    int rollbackCount,         // count ROLLBACK_COMPLETED
    Duration mttr,             // mean NODE_FAILED -> next NODE_PASSED, same nodeId
    Duration endToEndLatency,  // RUN_STARTED -> RUN_COMPLETED, minus approval wait
    int approvalCount,
    int policyViolations
) {}
```

Subtracting human approval wait from end-to-end latency is a small thing that
reads as real operational thinking. Do it, and note why.

---

## 7. CLI

```
orchestrator run      --scenario greenfield
orchestrator resume   --run <runId>
orchestrator approve  --run <runId> --node <nodeId> [--deny --reason "..."]
orchestrator metrics  --run <runId>
orchestrator replay   --run <runId> [--to-seq N]
orchestrator lineage  --run <runId> --decision <decisionId>
```

`replay --to-seq N` is your rollback demo *and* your audit demo in one command.

---

## 8. The three scenarios

| Scenario | Requirement given | What it must visibly demonstrate |
|---|---|---|
| **Greenfield** | "Build a URL shortener with shorten, redirect, and stats APIs" | Full DAG, parallel Test+Docs branch, clean run |
| **Brownfield** | "Add custom aliases and link expiration" | Impact analysis on existing `target-app/`, re-plan when the Architecture output changes, `REQUIRE_APPROVAL` fires on the schema change |
| **Ambiguous** | "Make the shortener faster" | RequirementsAgent emits ambiguities, run **parks** in `AWAITING_APPROVAL`, you answer, `resume` continues with a different plan |

The ambiguous scenario is the showpiece. Record the terminal session: it halts,
asks, waits, you answer, it re-plans. That is the whole assessment in ninety
seconds.

---

## 9. Build order (tonight → tomorrow)

**Tonight, ~5h. Each step leaves something demoable.**

1. `journal/` + `graph/` + `StateFolder` — 90 min. Test: write events, fold, assert state.
2. `engine/Executor` with parallel levels + join barrier — 60 min.
3. `gate/` + `ApprovalGate` park/resume — 60 min. **Highest-value demo.**
4. Retry + rollback via replay-to-seq — 45 min.
5. `Agent` interface + `RequirementsAgent` + `CachedFallbackClient` — 45 min. Stub the other four.

If time runs out, **1–3 are the ones that matter.** 4 can move to tomorrow morning.

**Tomorrow.** Four remaining agents (2h) → URL shortener baseline, lean (2h) →
three scenario runs (2h) → architecture doc, README, engineering summary (2h).

---

## 10. Assumptions to state in the final summary

Requirement §4.1 asks you to identify ambiguity, and §3 puts "ambiguous
requirements" in scope. The spec itself is ambiguous — say so, in writing:

1. **Generation boundary.** The spec does not define whether the orchestrator
   generates the target application or governs a human generating it. Interpreted
   as: the orchestrator drives generation for the demo scenarios; a hand-written
   baseline exists so the brownfield scenario has a real codebase to reason about.
2. **Agent autonomy.** Agents are LLM-backed with cached fallback, bounded by
   gates and policy. No agent writes outside `target-app/`.
3. **Scale.** Prototype scale — single process, local filesystem journal, no
   distributed coordination. Production would need a durable log and snapshotting.
4. **Security.** Policy rules are illustrative, not a complete control set. No
   SAST/DAST integration.

Naming limitations scores under "clarity and defensibility of decisions." It does
not cost you points — hiding them does.
