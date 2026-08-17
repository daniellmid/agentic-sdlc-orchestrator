# Architecture Overview

Agentic SDLC Orchestrator — a governance layer that coordinates AI agents through
a software development lifecycle under enforced policy, with human approval
checkpoints and an audit-grade event trail.

**Java 17 · Gradle (Groovy DSL) · Spring Boot 3.2.5 (target app only) · H2**

---

## 1. What this system is

The repository contains **two programs**:

| Subproject | What it is | Role |
| --- | --- | --- |
| `orchestrator/` | Plain Java 17 CLI. No Spring, no web server. | The governance system. The engineered artifact. |
| `target-app/` | Spring Boot 3.x REST API — a URL shortener. | The thing the orchestrator governs and generates. |

The distinction matters for reading the rest of this document. The URL shortener
is the *workload*; it is deliberately small. The orchestrator is the system under
design, and every architectural decision below concerns it.

---

## 2. Core architectural decision: state is derived, not stored

**The orchestrator never mutates and persists a state object.** It appends
immutable `AuditEvent` records to `runs/<runId>/run.jsonl` and reconstructs
`WorkflowRun` by folding over that log.

This single decision satisfies seven distinct requirements without additional
infrastructure:

| Capability | How the journal provides it |
| --- | --- |
| Audit-grade traceability | The journal *is* the audit trail. Nothing is written twice, nothing is rewritten. |
| Stateful, non-linear execution | Resume = replay the log, then continue. The process can exit entirely between stages. |
| Human approval checkpoints | Park (persist, exit), resume on approval. No long-lived process holding state in memory. |
| Rollback | Replay to sequence *N*; discard the tail. |
| Decision lineage | `DECISION_RECORDED` events carry `derivedFrom`, forming a causal graph across stages. |
| Reliability metrics | Every metric is an aggregation over event types. No separate metrics store. |
| Actor attribution | Every event records `AGENT`, `HUMAN`, or `SYSTEM`. Who authorized what is not inferred — it is recorded. |

`JournalWriter` opens the file with `CREATE` + `APPEND` only. Policy rule
`ARCH-001` blocks any generated code that would truncate or delete it — the
system enforces its own core invariant on itself.

**Trade-off, stated plainly:** replay cost is linear in run length. Acceptable at
prototype scale. Production would snapshot every *N* events and replay from the
last snapshot. See TESTING.md §Limitations.

---

## 3. Components

```
com.assessment.orchestrator
├── graph/        Dag, Node, Edge, RetryPolicy, ImpactLevel, AgentType
├── state/        WorkflowRun, NodeExecution, RunStatus, NodeStatus,
│                 RunContext, Artifact, Decision
├── journal/      AuditEvent, EventType, Actor, JournalWriter,
│                 JournalReader, StateFolder, ApprovalGrants
├── engine/       Executor, GateRegistry, ReplanDetector
├── gate/         Gate, GateResult, EntryGate, ExitGate, ApprovalGate
├── policy/       PolicyRule, Severity, PolicyViolation, PolicyEngine,
│                 rules/ (7 rule-type implementations)
├── agent/        Agent, AgentResult, JournalingLlmCallListener,
│                 agents/ (5 SDLC agents + AbstractLlmAgent)
├── llm/          LlmClient, ClaudeClient, CachedFallbackClient,
│                 LlmCallListener, PromptSanitizer
├── metrics/      MetricsCollector, RunMetrics
└── cli/          Main, ScenarioLoader
```

### Enforced dependency direction

```
graph/   -> nothing
state/   -> graph/
journal/ -> state/, graph/
gate/    -> state/, graph/
policy/  -> state/
agent/   -> state/, graph/, llm/, journal/
engine/  -> everything above
cli/     -> engine/
```

`state/` must not import `journal/` or `engine/`. `journal/` must not import
`engine/`. `llm/` depends on nothing in the orchestrator — it defines the
`LlmCallListener` interface, and `agent/` supplies the journaling implementation,
so LLM observability reaches the audit trail without inverting the layering.

The orchestrator's own package graph is acyclic and one-directional, mirroring
the acyclic task graph it executes. Not a coincidence: the constraint that makes
a DAG executable is the constraint that keeps a codebase navigable.

---

## 4. Orchestration model

### 4.1 The graph

A scenario is a YAML file defining a `Dag` of `Node`s. Each node declares:

- `type` — which agent executes it
- `dependsOn` — upstream nodes that must pass first
- `entryGateIds` / `exitGateIds` — gate identifiers, resolved at execution time
- `retryPolicy` — max attempts, backoff, rollback-on-exhaustion
- `requiresApproval` — whether a human must authorize before execution
- `impactLevel` — `LOW` | `MEDIUM` | `HIGH`

Nodes hold gate **identifiers**, not gate objects. A `GateRegistry` in `engine/`
resolves ids to implementations. This keeps `graph/` dependency-free, makes
`Node` trivially deserializable from configuration, and makes gate wiring a
configuration concern rather than a code concern — the same treatment given to
policy rules.

`Dag.validateAcyclic()` fails fast at load. `Dag.executionLevels()` returns
`List<Set<String>>` — a topological sort grouped into **parallel batches**.

### 4.2 The executor loop

```
load Dag; validateAcyclic()
replay journal -> WorkflowRun   (empty for a fresh run)
loop:
    check stop.flag  ->  emit SAFE_STOP, exit cleanly at the barrier
    ready = nodes whose dependsOn are all PASSED, status in {PENDING, STALE}
    if ready is empty and nothing RUNNING -> COMPLETED or FAILED
    for each node in ready, IN PARALLEL:
        if requiresApproval and not NODE-approved:
            emit APPROVAL_REQUESTED {scope:NODE}; mark BLOCKED
            set run AWAITING_APPROVAL; persist; return from process
        entry gates  -> blocked? emit GATE_ENTRY_BLOCKED, mark BLOCKED
        snapshot(context)
        attempt = 1
        do:
            emit NODE_STARTED
            result = agent.execute(node, ctx, attempt, priorViolations)
            exit gates + PolicyEngine.evaluate(result)
              REQUIRE_APPROVAL not yet granted for that ruleId
                  -> emit APPROVAL_REQUESTED {scope:POLICY, ruleId}; park
              BLOCK      -> emit POLICY_VIOLATION + NODE_FAILED
              WARN       -> emit POLICY_VIOLATION; continue
            pass -> emit NODE_PASSED, write artifacts, record decisions
            fail -> attempt < max ? RETRY_SCHEDULED, backoff, attempt++
                                  : rollback(snapshot), mark FAILED
        while attempt <= maxAttempts
    JOIN BARRIER — wait for the entire level
    ReplanDetector: for each node just PASSED, compare output hash against the
        prior run. Changed? mark all transitive downstream nodes STALE and emit
        REPLAN_TRIGGERED + NODE_MARKED_STALE.
```

**Parallelism.** `Executors.newFixedThreadPool` sized to the widest DAG level,
joined per level via `invokeAll`. In the greenfield scenario, `test` and `release`
are independent and start at the same millisecond; the run does not advance until
both complete. This is fan-out with a synchronization barrier, not sequential
chaining.

**Safe-stop.** A `stop.flag` file in the run directory is checked at the top of
each level. When present the executor emits `SAFE_STOP` and exits at the barrier,
never mid-node — so no node is left in an indeterminate state.

**Events precede effects.** Every state transition is journaled *before* the
effect it describes. A crash cannot produce an effect with no record of it.

### 4.3 Two kinds of approval

This distinction is the heart of controlled autonomy, and it is a modelling
decision that was initially wrong (see ENGINEERING_SUMMARY.md).

| | Declared in advance | Triggered by output |
| --- | --- | --- |
| **Source** | `Node.requiresApproval` in scenario YAML | Policy rule with `severity: REQUIRE_APPROVAL` |
| **When** | Before the node executes | After the agent produces artifacts |
| **Scoped to** | The node | The node **and** the specific `ruleId` |
| **Example** | "implementation is HIGH impact; a human authorizes it" | "the agent touched an entity class; CHG-001 demands review" |

Approval events carry `{"scope":"NODE"}` or `{"scope":"POLICY","ruleId":"..."}`.
A NODE grant does not satisfy a POLICY hold and vice versa. A POLICY grant
satisfies that rule for the remainder of the run, so the node does not re-park on
the same finding.

The second kind is the more interesting one: a gate configured in advance is
governance by prediction, whereas a gate that fires because of what an agent
actually *chose to do* is governance by observation. Only the second scales to
work you did not anticipate.

### 4.4 Decision lineage

Every agent emits `Decision` records: `decisionId`, `question`, `choice`,
`rationale`, and `derivedFrom` — a list of upstream `decisionId`s the choice
depended on. Journaled as `DECISION_RECORDED`, reconstructed into `RunContext` by
replay, queryable via `orchestrator lineage`.

From the completed greenfield run (`b687183e`):

```
requirements-decision-0  "track click count and creation timestamp"
        ↓
architecture-decision-1  "single JPA entity UrlMapping, shortCode unique-indexed"
        ↓
implementation-decision-0 "explicit table url_mappings, unique index on short_code"
        ↓
test-decision-1          "integration test on duplicate insert expects
                          DataIntegrityViolationException"
```

Four stages, each citing its antecedent. `release-decision-0` cites fifteen
upstream decisions. This answers *why does the code look like this* without
reading the code.

---

## 5. Policy as data

`orchestrator/src/main/resources/policies.yaml` holds **20 rules** in three
categories. `PolicyEngine` loads them via SnakeYAML and dispatches by `type`.
Adding a rule of an existing type requires **no code change** — there is a test
asserting exactly that.

| Category | Rules | Concern |
| --- | --- | --- |
| `SECURITY` | SEC-001 … SEC-007 | Credentials, PII in logs, SSRF, code enumeration, prompt injection, rate limiting |
| `CHANGE_CONTROL` | CHG-001 … CHG-003 | Schema changes, write-path containment, test deletion |
| `ENGINEERING_STANDARDS` | CONV-001 … CONV-006, ARCH-001 | House conventions, coverage, dependency governance, journal immutability |

Seven rule types: `REGEX_DENY`, `REGEX_REQUIRE`, `REGEX_REQUIRE_ALL`,
`PATH_TOUCHED`, `PATH_DENY`, `DELETION_DETECTED`, `COVERAGE_MIN`. An unrecognized
`type` throws at load — a typo that silently disabled a security rule would be
the worst available failure mode, so configuration fails loudly rather than
skipping quietly.

Content rules evaluate the **files written to disk**, per rule scope, not the raw
LLM response. `CoverageMinRule` parses the Jacoco XML report; `onReportMissing:
BLOCK` means a missing report fails closed.

### Two layers, deliberately

Conventions are expressed twice:

- **`CLAUDE.md`** — generation guidance, read by the coding agent. *Advisory.*
- **`policies.yaml`** — executable rules, evaluated at exit gates. *Mandatory.*

Guidance shapes output; gates guarantee it. An agent can ignore a prompt. It
cannot ignore a gate. Enforcement lives in the governance layer, not the build
tool — Gradle *measures* coverage, the policy engine *decides*.

---

## 6. Agents

Five agents implement `Agent`, sharing `AbstractLlmAgent`:

| Agent | Consumes | Produces |
| --- | --- | --- |
| `RequirementsAgent` | raw requirement text | normalized spec, ambiguity list, assumptions |
| `ArchitectureAgent` | spec | component design, OpenAPI spec |
| `ImplementationAgent` | design + spec | Java source into `target-app/` |
| `TestAgent` | source + spec | JUnit unit and integration tests |
| `ReleaseReadinessAgent` | everything upstream | README, risk register, release checklist |

Each returns an `AgentResult` parsed from a JSON envelope (`artifacts`,
`decisions`, `ambiguities`). Malformed JSON throws `OrchestrationException`,
which the executor treats as a node failure subject to the retry policy.

### Trust boundary

Requirement text is untrusted input reaching a model whose output becomes
executable code. `PromptSanitizer.delimitUserContent()` wraps it in explicit
untrusted-content markers and places it in the **user turn only** — never
interpolated into the system prompt. Policy SEC-006 enforces that the
sanitization path exists.

Defense in depth: even if injection succeeded, generated output still passes
through SEC-001 (credentials), SEC-002 (logging), and CHG-002 (write-path
containment). Artifact paths are additionally checked for traversal before any
file is written, because a model-supplied path is model-supplied input.

### Corrective retry

On attempt > 1 the agent receives the prior attempt's `BLOCK` violation messages
in its user turn, and `CachedFallbackClient` bypasses the cache so the retry
issues a genuinely fresh call. Retry that replays a cached failure is not retry;
retry that feeds back *why* it failed is materially different from retry that
merely repeats.

### Resilience

`CachedFallbackClient` decorates `ClaudeClient`: cache hit short-circuits;
otherwise a bounded retry (3 attempts, exponential backoff) on 429/5xx/timeout;
on exhaustion it falls back to a cached response if one exists, else throws.
Every path notifies `LlmCallListener`, and `JournalingLlmCallListener` writes
`LLM_FALLBACK` at WARN severity — so a degraded run is visible in the audit
trail rather than silently succeeding.

The committed `cache/` directory makes scenario runs reproducible for a reviewer
without an API key, while exercising the same code path.

---

## 7. Observability and metrics

`MetricsCollector` folds a journal into `RunMetrics`:

| Metric | Derivation |
| --- | --- |
| `successRate` | `NODE_PASSED / (NODE_PASSED + NODE_FAILED)` |
| `retryCount` | count of `RETRY_SCHEDULED` |
| `rollbackCount` | count of `ROLLBACK_COMPLETED` |
| `mttr` | mean interval from `NODE_FAILED` to the next `NODE_PASSED` for the same node |
| `endToEndLatency` | `RUN_STARTED` → `RUN_COMPLETED`, **minus time spent `AWAITING_APPROVAL`** |
| `approvalCount` | count of `APPROVAL_GRANTED` |
| `policyViolations` | count of `POLICY_VIOLATION` |

Excluding human wait time from end-to-end latency is deliberate: a run that
parked overnight for approval did not take fourteen hours of machine time, and
conflating the two makes the metric useless for capacity planning.

**22 event types** cover the full lifecycle: run start/complete/fail, node
transitions, gate results, policy violations, retries, rollbacks, approvals
(requested/granted/denied), decisions, replanning, safe-stop, and LLM fallback.

---

## 8. Control flow surface — the CLI

```
run      --scenario <id>                       start a fresh run
resume   --run <runId>                         replay journal, continue
approve  --run <id> --node <n> [--scope NODE|POLICY] [--rule <id>]
                                               scope auto-detects from the journal
metrics  --run <runId>                         print RunMetrics
replay   --run <runId> [--to-seq N]            human-readable journal
lineage  --run <runId> --decision <id>         print the derivedFrom chain
```

Exit codes: `0` COMPLETED · `1` FAILED · `2` AWAITING_APPROVAL. Distinct codes
matter for CI integration — a run awaiting a human is not a failed run.

**`approve` and `resume` are separate commands by design.** Approving records an
authorization; resuming executes. Separating them means the approver need not be
the operator, and the authorization is a durable journal fact rather than a side
effect of a process invocation.

---

## 9. Key decisions, summarized

| Decision | Rationale | Trade-off accepted |
| --- | --- | --- |
| Event-sourced derived state | Seven requirements from one mechanism; immutability makes the log evidence, not documentation | Replay cost linear in run length |
| Journal as the only persistence | No database, no schema migration, human-readable, diffable, committable as evidence | No concurrent-writer safety |
| Nodes reference gates by id | Keeps `graph/` dependency-free and `Node` deserializable; gate wiring becomes configuration | One indirection at execution time |
| Policy rules as YAML data | New rules need no code change; the rule set is reviewable by non-authors | Regex matching yields false positives |
| Two-layer conventions (prompt + gate) | Guidance can be ignored; gates cannot | Same rule maintained in two places |
| Scoped approvals (NODE vs POLICY) | Predicted and observed risk are different governance events | Two approvals on one node can surprise an operator |
| Enforcement in the orchestrator, not Gradle | Governance belongs in the governance layer | Build alone does not fail on low coverage |
| Plain Java for the orchestrator | No Spring context to reason about in a CLI; startup is instant; the dependency graph is fully visible | No DI container conveniences |
| Fixed thread pool (not virtual threads) | Java 17 target | Marginally less efficient at high fan-out |

---

## 10. Verified behaviour

Greenfield run `b687183e-2e85-44de-9171-97bea1e147c8` — `RUN_COMPLETED`, all
five nodes `PASSED`. The committed journal demonstrates, in one run: entry and
exit gates, a human approval checkpoint with `actor=HUMAN`, parallel fan-out of
`test` and `release` with a join barrier, artifact hashing, and four-stage
decision lineage.

Earlier committed runs demonstrate the failure paths: `CONV-004` blocking
non-compliant generated tests, `RETRY_SCHEDULED` → second attempt → `ROLLBACK`,
and `CHG-001` firing `REQUIRE_APPROVAL` at runtime on a schema change while the
parallel branch continued independently.

Both sets are retained deliberately. A system that only ever succeeds has not
demonstrated that its guardrails work.
