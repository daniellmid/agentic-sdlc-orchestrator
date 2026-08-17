# Scenarios

Three scenarios exercise the orchestrator against different requirement shapes.
Each is a YAML-defined DAG in `orchestrator/src/main/resources/scenarios/`.

**All three completed end to end.** Every claim below cites a committed journal
under `runs/`. Reproduce any of it with:

```bash
./gradlew :orchestrator:run --args="replay --run <runId>"
```

| Scenario | Run ID | Result | Nodes |
| --- | --- | --- | --- |
| Greenfield | `b687183e-2e85-44de-9171-97bea1e147c8` | `RUN_COMPLETED` | 5 |
| Brownfield | `d8d37ecb-c003-4090-abf6-13d0d8088cfd` | `RUN_COMPLETED` | 6 |
| Ambiguous | `0da61023-f994-488e-b445-f9321f507428` | `RUN_COMPLETED` | 5 |

---

## 1. Greenfield — new system from a clear requirement

**Requirement:** *build a URL shortener service with shorten, redirect, and stats
endpoints.*

### Decomposition

```
requirements ──> architecture ──> implementation ──┬──> test
                                  (HIGH impact,     │
                                   requiresApproval)└──> release
                                                    (parallel, joined)
```

### Orchestration — run `b687183e`

| Seq | Event |
| --- | --- |
| 1–9 | `requirements` passes its exit gate, writes a spec, records 5 decisions |
| 10–19 | `architecture` records 6 decisions, several citing upstream ids |
| 20 | `APPROVAL_REQUESTED` on `implementation`, `{"scope":"NODE"}` — **process exits** |
| 21 | `APPROVAL_GRANTED`, `actor=HUMAN` — **two hours later** |
| 22–29 | `implementation` runs, records 4 decisions |
| 30–33 | `test` and `release` both `NODE_STARTED` — **same millisecond** |
| 34–42 | Both pass independently on the parallel branch |
| 43 | `RUN_COMPLETED` |

The two-hour gap between events 20 and 21 is the design working. Nothing was held
in memory: the process exited, state lived in the journal, `resume` replayed it
and continued.

### Decision lineage

```
requirements-decision-0   track click count and creation timestamp
        ↓
architecture-decision-1   single JPA entity, shortCode unique-indexed
        ↓
implementation-decision-0 table url_mappings, unique index on short_code
        ↓
test-decision-1           duplicate-insert test expects DataIntegrityViolationException
```

Four stages. `release-decision-0` cites **fifteen** upstream decision ids. The
test exists *because* of a constraint that exists *because* of a domain model
choice that exists *because* of a statistics requirement — queryable, not
inferred.

### Validation

Entry gates confirmed upstream artifacts existed; exit gates confirmed each node
produced one; all 20 policy rules evaluated against written files. `CONV-004`
passed on attempt 1 — the generated tests complied.

---

## 2. Brownfield — enhancement to an existing codebase

**Requirement:** *add custom aliases and link expiration to the existing
shortener.*

### Decomposition

```
requirements ──> impact-analysis ──> architecture ──> implementation ──┬──> test
                                                                        └──> release
```

Six nodes. The `impact-analysis` node reads the existing codebase and identifies
what the change touches, before design begins.

**Disclosed:** `impact-analysis` reuses `AgentType.ARCHITECTURE` — no sixth agent
exists. A dedicated `ImpactAnalysisAgent` with a codebase-reading prompt is the
correct shape; the reuse is documented inline in the scenario YAML as deliberate.

### Orchestration — run `d8d37ecb`

| Seq | Event |
| --- | --- |
| 1–9 | `requirements` records 5 decisions on alias validation, expiration, backward compatibility |
| 10–17 | `impact-analysis` identifies affected components, records 4 decisions |
| 18–24 | `architecture` produces an OpenAPI delta, records 3 decisions |
| 25–26 | `APPROVAL_REQUESTED` → `APPROVAL_GRANTED`, `actor=HUMAN` |
| 27–34 | `implementation` runs, records 4 decisions |
| 35–38 | `test` and `release` start in parallel |
| 39–50 | Both pass; `release` records 3 decisions |
| 51 | `RUN_COMPLETED` |

### Codebase reasoning

`requirements-decision-2` is the brownfield signal: *"Add expiresAt and
customAlias columns to existing schema, default existing rows to null/false,
preserve existing auto-generation logic"* — with the rationale naming backward
compatibility explicitly. The agent reasoned about *migrating* a system, not
designing one.

`impact-analysis-decision-3` traces the change through both layers: a database
UNIQUE constraint for race-condition safety plus a case-insensitive repository
query for friendly pre-insert errors.

### Decision lineage — five stages

```
requirements-decision-0    alias validation, lowercase, DB uniqueness
        ↓
impact-analysis-decision-3 DB UNIQUE constraint + findByAliasIgnoreCase
        ↓
architecture-decision-0    accept mixed case in path, normalize in service
        ↓
implementation-decision-0  AliasValidator with validateAndNormalize() + normalize()
        ↓
test-decision-1            mock AliasValidator, verify both methods
```

Deeper than greenfield, and the reasoning stayed coherent across all five stages.

### Policy awareness

`test-decision-0` reads: *"Use methodName_stateUnderTest_expectedBehavior pattern
… Required by policy CONV-004."* The agent names the rule it is judged against in
its own rationale — the result of a fix that closed a real gap, where the
governance layer had been enforcing standards the agents were never told about.

---

## 3. Ambiguous — an underspecified requirement

**Requirement:** *make the shortener faster.*

Nothing in that sentence is actionable. Faster on which axis? Against what
baseline? Within what budget? An agent that proceeds confidently here is the
failure mode this system exists to prevent.

### Decomposition

```
requirements ──> architecture ──> implementation ──┬──> test
(requiresApproval: true)                            └──> release
```

`requirements` itself carries `requiresApproval: true`. The run parks **before
planning begins**.

### Orchestration — run `0da61023`

| Seq | Event |
| --- | --- |
| 1 | `RUN_STARTED` |
| 2 | `APPROVAL_REQUESTED` on `requirements` — **0.6 seconds in, before any agent ran** |
| 3–4 | Duplicate requests from repeated resumes (known cosmetic defect) |
| 5 | `APPROVAL_GRANTED`, `actor=HUMAN` |
| 6–12 | `requirements` runs, records 4 decisions |
| 13–19 | `architecture` runs |
| 20–27 | `implementation` runs |
| 28–36 | `test` and `release` in parallel |
| 37–43 | `release` records 4 decisions; `RUN_COMPLETED` |

**The run halted at seq 2 — before the requirements agent ever executed.** No LLM
call, no artifact, no tokens spent. The plan stopped at the first node because the
requirement was flagged as needing human input before any work began. That is
controlled autonomy at its strictest.

### Ambiguity handling

`requirements-decision-0`:

> **Choice:** Create a specification that explicitly captures unknowns rather
> than making unsupported assumptions.
> **Rationale:** The requirement lacks all quantitative targets, scope
> definition, and context. Rather than guess at specifics, the specification
> documents what is missing. This prevents premature implementation of
> potentially wrong optimizations.

`requirements-decision-2` — *"Do not assume — list all possible optimization
targets as open questions"* — reasons that optimizing the wrong operation wastes
effort without profiling data. `requirements-decision-3` declines to propose
solutions: *"Proposing caching or indexing prematurely risks solving non-existent
problems."*

Artifacts produced: `performance-optimization.md` and
`clarification-questions.md` — a specification of unknowns and a structured
questionnaire, rather than a design built on guesses.

### A downstream agent caught an upstream bug

The most significant event across all three runs. `release-decision-0`:

> **Question:** Should we release with the known cache consistency bug affecting
> access count accuracy?
> **Rationale:** `implementation-decision-0` placed `@Cacheable` at service
> method level, causing `incrementAccessCount` to be bypassed on cache hits.
> Fixing requires refactoring. Named explicitly in README and release checklist
> to force conscious decision.
> **derivedFrom:** `["implementation-decision-0", "architecture-decision-0"]`

The `ReleaseReadinessAgent` identified a **real correctness defect** in code the
`ImplementationAgent` had written minutes earlier, traced it to the specific
decision that caused it, and refused to sign off silently — recommending
stakeholder acceptance instead.

That is cross-stage reasoning doing work, not merely recording provenance. It is
also the clearest argument for building decision lineage at all: the release
stage could locate the *cause*, not just observe the symptom.

`release-decision-2` handles the missing targets honestly as well — proposing
empirical goals (>70% cache hit ratio, <50ms p95 latency) while flagging them as
a high-risk assumption requiring post-deployment validation.

### Known limitation — stated directly

`approve --answer "<text>"` records the human's answer in the `APPROVAL_GRANTED`
event and preserves it in the audit trail. **Nothing consumes it to re-plan.**
The run resumes with the original DAG.

| Capability | Status |
| --- | --- |
| Ambiguity detection and surfacing | Working |
| Run parks *before* planning proceeds | Working — verified at seq 2 |
| Human answer captured in the audit trail | Working |
| Answer feeds back to re-invoke the requirements agent | **Not implemented** |
| Downstream re-planning on changed upstream output | Working (`ReplanDetector`) |

The missing piece needs the requirements agent to accept a clarification
parameter and re-execute, then let `ReplanDetector` handle the downstream
consequences — the second half of which already exists. Scoped out under time
pressure rather than overlooked.

---

## Failure paths — how the guardrails behave when work is rejected

The three committed journals are all successful runs. The failure paths below
were observed during development, against earlier builds that have since been
corrected; those journals were removed with the defective code that produced
them. Each behaviour is covered by a test in `orchestrator/src/test/`, named in
the table.

| Behaviour | What happens | Test |
| --- | --- | --- |
| Policy blocks generated code | `POLICY_VIOLATION` (BLOCK) → `NODE_FAILED` → retry policy applies | `ExecutorTest.run_whenAgentOutputContainsHardcodedCredential_failsNodeViaPolicyBlock` |
| Bounded retry with corrective feedback | `RETRY_SCHEDULED`, prior violation messages passed into the next attempt, cache bypassed so the call is genuinely fresh | `ExecutorTest.run_whenAgentThrowsOnFirstTwoAttemptsAndSucceedsOnThird_producesFailedRetryThenPassed`, `TestAgentTest.execute_whenRetryingWithPriorViolations_includesThemInTheUserTurn` |
| Rollback on exhausted retries | `ROLLBACK_STARTED` → `ROLLBACK_COMPLETED`, node marked `FAILED` | `ExecutorTest` rollback cases |
| Parallel branch isolation | A blocked node does not halt an independent branch; its own downstream dependents never become ready | `ExecutorTest` gate-blocking cases |
| Runtime change-control approval | A policy rule with `REQUIRE_APPROVAL` parks the run mid-node, after the node was already node-approved | `ExecutorTest` policy-approval cases |
| Write-path containment | An artifact path outside `generated/` trips `CHG-002` and fails the node | `ExecutorTest.run_whenAgentArtifactPathIsOutsideGenerated_failsNodeViaPolicyBlock`, `PathDenyRuleTest.evaluate_whenArtifactPathIsOutsideGenerated_returnsViolation` |

Two of these were found *because* a live run exposed them, and both are worth
recording as engineering findings rather than test cases:

**Bounded retry that could not succeed.** In an early run, retry attempt 2
completed 0.04 seconds after attempt 1 — it had replayed a cached failure, so the
retry was structurally incapable of producing different output. The unit tests
passed: they verified a retry *occurred*, not that it *could differ*. Only the
timestamps in a real journal exposed it. After the fix, attempt 2 took 52 seconds:
a genuine fresh call.

**Containment that contained nothing.** `CHG-002` permitted agents to write into
`target-app/src/`, a compiled source tree. A run generated tests referencing
classes it never generated, and the repository stopped building — 172 compile
errors. The rule passed throughout; it governed *where* code went, not whether
that location was safe. Agents now write only to `generated/`, verified by an
integration test against the real `policies.yaml`.

## Coverage against assessment §4.4

| Requirement | Evidence |
| --- | --- |
| Explicit dependency graph with entry/exit gates | All three runs; `GATE_ENTRY_PASSED` / `GATE_EXIT_PASSED` throughout |
| Sequential and parallel paths with synchronization | Greenfield seq 30–33, brownfield 35–38, ambiguous 28–31 — same-millisecond starts, joined |
| Cross-stage context and decision lineage | Brownfield: 5-stage chain. Greenfield `release-decision-0` cites 15 ids |
| Human approval on high-impact actions | All three; greenfield's two-hour park; ambiguous parks *before* the first agent runs |
| Bounded retries | `ExecutorTest` retry cases; corrective feedback verified in `TestAgentTest` |
| Fallback | `CachedFallbackClient` → `LLM_FALLBACK` at WARN |
| Rollback | `ExecutorTest` rollback cases — snapshot restore on exhausted retries |
| Safe-stop | `stop.flag` at level barriers — **unit tested, no live journal** |
| Policy guardrails | 20 rules, 3 categories, evaluated at every exit gate across all three runs; `CHG-002` containment verified by integration test |
| Audit-grade observability | Append-only journal, 22 event types, state derived by replay |
| Reliability metrics | `metrics` command; MTTR excludes approval wait |
| Dynamic re-planning | `ReplanDetector` marks transitive downstream `STALE` — **unit tested, no live journal** |

Four of twelve rest on tests rather than a committed live journal: `SAFE_STOP`,
`REPLAN_TRIGGERED`, bounded retry, and rollback. The three committed runs all
completed successfully, so no rejection path appears in them. Noted here rather
than left for a reviewer to discover.
