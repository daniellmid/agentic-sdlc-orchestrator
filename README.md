# Agentic SDLC Orchestrator

A governance layer that coordinates AI agents through a software development
lifecycle — with an explicit dependency graph, entry/exit gates, executable
policy, human approval checkpoints, bounded retries with rollback, and an
append-only audit journal from which all run state is derived.

The workload it governs is a URL shortener REST API. **The orchestrator is the
engineered artifact; the shortener is what it produces.**

- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — components, orchestration model, control flow, key decisions
- [`docs/SCENARIOS.md`](docs/SCENARIOS.md) — the three scenarios, with journal evidence
- [`docs/TESTING.md`](docs/TESTING.md) — testing approach, limitations, trade-offs
- [`docs/ENGINEERING_SUMMARY.md`](docs/ENGINEERING_SUMMARY.md) — plan, rationale, risks, assumptions
- [`docs/FINDINGS.md`](docs/FINDINGS.md) — running log of ambiguities, conflicts, and security findings
- [`docs/DESIGN.md`](docs/DESIGN.md) — the design spec the implementation was built against

---

## Prerequisites

| | |
| --- | --- |
| JDK | 17 (pinned via Gradle toolchain) |
| Build | Gradle wrapper included — no local Gradle needed |
| API key | Optional. See below. |

## Setup

```bash
git clone <repo-url>
cd Assessment
./gradlew build          # compiles both subprojects, runs all tests
```

A green build confirms the environment. No further setup is required to read the
committed runs, inspect the audit journals, or run the test suite.

### API key (only needed for fresh scenario runs)

The agents call the Anthropic Messages API. Set the key in the shell you run
from:

```bash
export ANTHROPIC_API_KEY="sk-ant-..."          # macOS / Linux
$env:ANTHROPIC_API_KEY="sk-ant-..."            # PowerShell
```

`.env.example` documents the variable. **The key is never committed, never
logged, and never included in an exception message** — there is a test asserting
this, because policy SEC-001 blocks credential leakage in generated code and the
orchestrator holds itself to the rules it enforces.

**Running without a key:** the `cache/` directory is committed. Responses are
keyed by `sha256(system + user)`, so a scenario that has been run before replays
from cache and completes offline. This exercises the identical code path — the
cache lives behind `CachedFallbackClient`, which is also the resilience mechanism
for API failures.

---

## Running the orchestrator

```bash
./gradlew :orchestrator:run --args="run --scenario greenfield"
```

Scenarios: `greenfield` · `brownfield` · `ambiguous`

A run prints its progress and writes `runs/<runId>/run.jsonl`. It will **park**
at an approval checkpoint and exit — that is designed behaviour, not a failure.

### Exit codes

| Code | Meaning |
| --- | --- |
| `0` | `COMPLETED` |
| `1` | `FAILED` |
| `2` | `AWAITING_APPROVAL` — a human decision is required |

Gradle reports a non-zero exit as `BUILD FAILED`. **Exit 2 is not a failure** —
check the printed run status.

### Approving and continuing

```bash
./gradlew :orchestrator:run --args="approve --run <runId> --node implementation"
./gradlew :orchestrator:run --args="resume  --run <runId>"
```

`approve` records the authorization; `resume` executes. They are separate
commands so that the approver need not be the operator.

Scope is auto-detected from the journal. A node can require **two** distinct
approvals — one declared in the scenario (`scope: NODE`) and one triggered by a
policy rule on what the agent actually produced (`scope: POLICY`, with the
`ruleId`). If both apply, approve and resume twice. To pre-approve before the
request exists, pass `--scope` explicitly.

### Inspecting a run

```bash
./gradlew :orchestrator:run --args="metrics --run <runId>"
./gradlew :orchestrator:run --args="replay  --run <runId>"
./gradlew :orchestrator:run --args="replay  --run <runId> --to-seq 20"
./gradlew :orchestrator:run --args="lineage --run <runId> --decision architecture-decision-1"
```

`replay --to-seq N` reconstructs state as of event *N* — the same mechanism
rollback uses, and a direct demonstration that state is derived from the log.

### Stopping a run safely

```bash
touch runs/<runId>/stop.flag
```

Checked at the top of each execution level. The run emits `SAFE_STOP` and exits
at a barrier — never mid-node — so nothing is left indeterminate. Resume later.

---

## Running the URL shortener

```bash
./gradlew :target-app:bootRun
```

```bash
curl -X POST http://localhost:8080/api/shorten \
     -H "Content-Type: application/json" \
     -d '{"url":"https://www.schwab.com"}'
# 201 {"code":"aB3xK9","shortUrl":"http://localhost:8080/aB3xK9"}

curl -i http://localhost:8080/aB3xK9            # 302 + Location header
curl http://localhost:8080/api/aB3xK9/stats     # 200 {code,url,clicks,createdAt}
```

H2 in-memory; data does not survive restart. OpenAPI UI at
`http://localhost:8080/swagger-ui.html`.

---

## Tests and coverage

```bash
./gradlew test                                    # both subprojects
./gradlew :orchestrator:test :orchestrator:jacocoTestReport
```

HTML report: `<subproject>/build/reports/jacoco/test/html/index.html`

| Subproject | Tests | Coverage |
| --- | --- | --- |
| `orchestrator` | 90 | 89% instruction, 79% branch |
| `target-app` | 20 | 90% line |

Coverage is measured by Jacoco and **enforced by policy rule CONV-005** against
generated code — Gradle measures, the orchestrator decides. See
`docs/TESTING.md`.

---

## Repository map

```
Assessment/
├── settings.gradle · build.gradle · gradlew        Java 17 toolchain, Jacoco
├── CLAUDE.md                                       generation guidance (advisory)
├── README.md                                       this file
│
├── orchestrator/                                   plain Java 17 CLI — the graded artifact
│   └── src/main/
│       ├── java/com/assessment/orchestrator/
│       │   graph · state · journal · engine · gate · policy · agent · llm · metrics · cli
│       └── resources/
│           ├── policies.yaml                       20 executable rules (mandatory)
│           └── scenarios/                          greenfield · brownfield · ambiguous
│
├── target-app/                                     Spring Boot 3.x URL shortener
│   ├── build.gradle
│   └── src/                                        hand-written baseline ONLY
│
├── generated/                                      agent output — NOT part of the build
│   ├── b687183e-.../                               greenfield run output
│   ├── d8d37ecb-.../                               brownfield run output
│   ├── 0da61023-.../                               ambiguous run output
│   ├── unattributed/                               provenance unresolved — see below
│   └── README.md
│
├── runs/<runId>/run.jsonl                          three committed audit journals
├── cache/                                          committed LLM responses — offline reruns
└── docs/                                           ARCHITECTURE · SCENARIOS · TESTING
                                                    ENGINEERING_SUMMARY · FINDINGS · DESIGN
```

### `target-app/` vs `generated/` — the distinction that matters

**`target-app/`** is a real Gradle module. It compiles, has tests, and runs with
`bootRun`. It contains only the hand-written baseline
(`com.assessment.urlshortener`), which exists so the brownfield scenario has a
genuine codebase to reason about.

**`generated/`** holds everything the agents produced. Each subdirectory is a run
id matching `runs/<runId>/run.jsonl`, so a journal and its output share a name
and provenance needs no explanation. It is deliberately **not** wired into the
Gradle build.

Both properties were learned rather than designed.

Agents originally wrote straight into `target-app/src/`, and a run that generated
tests for classes it never generated broke the repository build entirely — 172
compile errors. Policy `CHG-002` permitted the write the whole time: it governed
*where* code went, not whether that location was safe.

Then, once contained, all runs shared one `generated/` namespace. Later runs
silently overwrote earlier ones — greenfield's architecture document and both
greenfield's and brownfield's release artifacts were destroyed on disk and
survive only in `cache/`. Scoping output by run is what fixed it, and the
collision table is recorded in `generated/README.md`.

`generated/unattributed/` holds nine files whose originating run could not be
established from the journals or the response cache. They are most likely from
development runs whose journals were removed. They are retained, labelled
honestly, and not guessed at.

The disclosed consequence of containment: because `generated/` is not a compiled
module, generated code is neither compiled nor coverage-measured during a run. A
promotion step — generated output moves into a compiled module, builds, tests,
and is coverage-gated before acceptance — is the top item in `docs/TESTING.md` §5.

---

## Where to look first

If you have five minutes: read a committed journal. Every claim in
`docs/ARCHITECTURE.md` is evidenced there.

```bash
./gradlew :orchestrator:run --args="replay --run b687183e-2e85-44de-9171-97bea1e147c8"   # greenfield
./gradlew :orchestrator:run --args="replay --run d8d37ecb-c003-4090-abf6-13d0d8088cfd"   # brownfield
./gradlew :orchestrator:run --args="replay --run 0da61023-f994-488e-b445-f9321f507428"   # ambiguous
```

Greenfield shows entry and exit gates, a human approval with `actor=HUMAN` that
the run survived for two hours across a process exit, `test` and `release`
executing in parallel with a join barrier, and decision lineage four stages deep.

Brownfield adds an impact-analysis stage and reaches five-stage lineage.

Ambiguous is the one to read if you only read one. The run halts 0.6 seconds in,
**before any agent executes**, because the requirement was flagged as needing
human input before planning. And at the end, the release agent identifies a real
cache-consistency defect in code the implementation agent wrote minutes earlier,
traces it to the specific upstream decision that caused it, and refuses to sign
off silently.

All three scenario runs are committed and all three completed. Rejection paths —
policy blocking non-compliant output, bounded retry with corrective feedback,
rollback, write-path containment — are covered by tests and enumerated in
`docs/SCENARIOS.md`.
