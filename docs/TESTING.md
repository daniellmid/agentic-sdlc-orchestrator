# Testing Approach, Limitations, and Trade-offs

---

## 1. Approach

### Test-first, with verified red

Every component was built by writing the test first, **running it to confirm it
failed for the intended reason**, then implementing. For bug fixes the discipline
was stricter: the fix was reverted (`git stash`), the new test was confirmed to
fail with the exact reported symptom, then the fix was restored and the suite
re-run green.

This is not ceremony. Two of the defects found in this build were tests that
passed against broken code:

- The retry mechanism had a passing unit test while being structurally incapable
  of succeeding in production (it replayed a cached failure).
- `CONV-004` had a passing rule test while never matching anything in a real run
  (it scanned escaped JSON instead of files on disk).

A test that has never been observed failing is a test of unknown value.

### Layers

| Layer | Tooling | What it proves |
| --- | --- | --- |
| Unit | JUnit 5, Mockito | Component logic in isolation; all dependencies mocked |
| Fold | JUnit 5 | `StateFolder` reconstructs correct state from event sequences — no I/O, pure function |
| Concurrency | JUnit 5 + `CountDownLatch` | Independent nodes execute concurrently; a level does not advance until all its nodes complete |
| Rule | JUnit 5 + `@TempDir` | Policy rules evaluate **real files with real newlines**, not response strings |
| LLM | Local `HttpServer` on loopback | `ClaudeClient` HTTP behaviour without touching the network or a real key |
| Web layer | `@WebMvcTest` | `target-app` controller mapping, validation, status codes; service mocked |
| CLI | Real process invocation | `run` / `resume` / `approve` / `metrics` / `replay` / `lineage` end to end against journal fixtures |
| End-to-end | Live scenario runs | Committed journals under `runs/` |

Naming throughout: `methodName_stateUnderTest_expectedBehavior` — the same
convention policy rule `CONV-004` enforces on generated code. The orchestrator
holds itself to the standards it applies.

### Results

| Subproject | Tests | Coverage |
| --- | --- | --- |
| `orchestrator` | 90 | 89% instruction, 79% branch |
| `target-app` | 20 | 90% line |

Per-package orchestrator coverage: `metrics` 99%, `state` 97%, `policy` 96%,
`graph` 95%, `policy.rules` 94%, `cli` 94%, `journal` 88%, `agent` and `gate`
87%, `engine` 86%, `llm` 79%. Nothing is untested; `engine` is lowest because it
has the most error-path branches.

`config/`, `constants/`, `*Application`, and `cli/Main` bootstrap are excluded
from the coverage denominator — otherwise untested boilerplate depresses the ratio
and the gate fires for the wrong reason.

### Coverage as an enforced gate

`CONV-005` in `policies.yaml` sets an 80% line threshold on generated code.
Jacoco produces the XML; `CoverageMinRule` parses it and decides.

`jacocoTestCoverageVerification` is deliberately **not** used. If Gradle owned
the gate, the policy engine would be decorative and governance would live in the
build tool rather than the governance layer. `onReportMissing: BLOCK` means a
missing report fails closed — a quality gate that silently passes when its input
is absent was the original form of this exact defect.

### Testing a non-deterministic system

Agents call an LLM; identical inputs can produce different code. The strategy:

1. **Mock the client for all agent tests.** Envelope parsing, prompt
   construction, sanitization, and lineage wiring are deterministic and tested as
   such.
2. **Assert on structure, not content.** That the requirement text lands in the
   user turn and never the system prompt is verifiable. That the model produces
   any particular sentence is not.
3. **Gates constrain the output envelope.** The system does not need deterministic
   generation; it needs bounded generation. Every artifact passes the same 20
   rules regardless of how the model phrased it.
4. **Commit the response cache.** Makes the *demo* reproducible. It does not make
   the *system* deterministic, and the distinction is not blurred anywhere in this
   documentation.

---

## 2. Limitations

Stated fully. Each is a known boundary, not a discovered surprise.

### Architectural

**Journal replay is linear in run length.** State is folded from the entire log on
every resume. Fine at prototype scale; production needs periodic snapshots with
replay from the last snapshot only.

**Single process, local filesystem.** No distributed coordination, no durable log,
no fencing. Two executors advancing the same run would corrupt it. Production
requires a durable append-only store and leader election.

**No concurrent-writer safety on the journal.** `JournalWriter` synchronizes
within a process. Nothing prevents a second process appending to the same file.

**`Dag` is not journal-derived.** It is loaded from scenario YAML keyed by the
recovered `scenarioId`. This is the one piece of state the journal does not own.
Deliberate and documented in `StateFolder`'s Javadoc — but it means a scenario
YAML edited between park and resume would silently change the plan.

### Policy engine

**Regex-based matching.** Produces false positives and misses semantic
violations. An AST-based check, or a real linter integrated as a gate, is the
correct approach. The transferable part of this design is *policy as data
evaluated at gates*; the matcher is replaceable.

**Bias toward over-blocking.** Where scoping is imprecise, the engine rejects work
that might be compliant rather than accepting work that might not be. For a
governance system that is the correct direction to fail, and it is a deliberate
choice rather than an accident.

**`DeletionDetectedRule` is narrow.** It tracks one output path per node, so it
detects "this node's tracked output disappeared" rather than performing a general
filesystem diff. Narrower than `CHG-003`'s description implies.

**Rules are illustrative, not a control set.** No SAST, no SCA, no secret
scanner. Twenty rules demonstrate the mechanism; they do not constitute security
coverage.

### Agents

**Correctness is unverified beyond gates.** Gates prove generated code satisfies
stated rules. They do not prove it is correct, compiles, or does what the
requirement asked. Human approval checkpoints exist precisely because this gap
cannot be closed by automation — which is the assessment's own stated principle.

**Generated code is not compiled during the run.** A node can pass every gate and
produce code that does not build. Adding `./gradlew :target-app:compileJava` as an
exit gate is the obvious next step and is not implemented.

**Agents write to their own package root.** The `ImplementationAgent` chose
`com.urlshortener` while the hand-written baseline is
`com.assessment.urlshortener`. `CHG-002` governs *paths*, not package identity,
so nothing caught it.

**Generated code is not compiled or coverage-measured.** Agent output now lands
in `generated/`, deliberately outside the Gradle build, after an incident where
generated tests referenced classes that were never generated and broke
`target-app`'s compilation entirely. The containment fixed the blast radius but
created a consequence: `CONV-005` resolves its Jacoco report path by inspecting
artifact prefixes, and `generated/` is not a compiled module, so **no coverage
report exists for it and the rule can no longer fire meaningfully on generated
code.** Coverage enforcement on generated output is currently aspirational. The
real fix is a promotion step — generated code moves into a compiled module,
compiles, tests, and is coverage-gated before it is accepted — which is the same
missing piece as "generated code is never compiled."

**`CHG-002` governed location, not consequence.** Writing into `target-app/src/`
was *permitted by policy* and still broke the repository. A containment rule that
allows a write into a compiled source tree has not actually contained anything.

**Ambiguous-scenario clarification does not re-plan.** `approve --answer` records
the human's response in the audit trail; nothing consumes it. See
`docs/SCENARIOS.md` §3.

**Cache stores responses, not their validity.** A response that parsed but failed
policy is cached. Fixed for retries (which bypass the cache) but a fresh run with
a warm cache still replays a previously non-compliant response.

### Target application

**H2 in-memory.** Data does not survive restart.

**No rate limiting.** `POST /api/shorten` is unauthenticated and unbounded.
`SEC-007` fires `WARN`, deliberately not upgraded to `BLOCK` — adding a token
bucket purely to silence a warning would contradict the project's own documented
accepted-risk position.

**`POST /shorten` is not idempotent.** A retried request mints a second code for
the same URL. Deduplicating would break per-link analytics; the trade-off is
documented rather than resolved.

**H2 in tests versus a different production engine.** H2 accepts and rejects
different SQL than Oracle or Postgres. Testcontainers with the real engine is the
current standard. H2-passing is **not** treated anywhere as proof the SQL is
correct.

**No SSRF integration test.** `DestinationValidator` resolves hostnames and
rejects loopback, RFC1918, and link-local ranges, and is unit-tested. It has not
been exercised against a live DNS-rebinding attempt.

### Operational

**Duplicate `RUN_COMPLETED`.** Resuming an already-completed run appends a second
`RUN_COMPLETED` rather than exiting early. Cosmetic; visible in the greenfield
journal at seq 43–44.

**Two commands to approve and continue.** Defensible — authorization and
execution are distinct acts, and separating them means the approver need not be
the operator — but it surprises a first-time operator, particularly when a node
requires two approvals of different scopes.

**Exit code 2 reads as `BUILD FAILED`.** Gradle treats any non-zero exit as
failure, so a correctly parked run looks like a broken one. Documented in the
README; a wrapper script would fix it.

---

## 3. Trade-offs

| Chosen | Alternative | Why | Cost |
| --- | --- | --- | --- |
| Event-sourced derived state | Mutable state in a database | Seven requirements from one mechanism; immutability makes the log evidence rather than documentation | Linear replay cost; no concurrent writers |
| JSONL on the filesystem | Embedded DB or Kafka | Human-readable, diffable, committable as reviewable evidence; no schema migration | No durability guarantees, no fencing |
| Policy as YAML data | Policy as code | New rules need no code change; the rule set is reviewable by people who did not write the engine | Regex imprecision; a config typo could disable a rule (mitigated by fail-loud-on-unknown-type) |
| Enforcement in the orchestrator | `jacocoTestCoverageVerification` | Governance belongs in the governance layer | `./gradlew build` alone does not fail on low coverage |
| Two-layer conventions (prompt + gate) | Prompt only, or gate only | Guidance shapes output, gates guarantee it; prompt-only drifts, gate-only makes agents guess | Same rule expressed in two places, able to diverge |
| Scoped approvals (NODE vs POLICY) | One approval per node | Predicted risk and observed risk are different governance events | Two approvals on one node surprises operators |
| Corrective retry with violation feedback | Plain retry | Retry that repeats identical input is not retry | Extra parameter threaded through the agent interface |
| Cache bypass on retry | Always use cache | A cached failure makes retry structurally useless | Retries cost real API calls |
| Over-block on ambiguous scope | Under-block | For governance, false positives are cheaper than false negatives | Legitimate work occasionally rejected |
| Plain Java for the orchestrator | Spring Boot | No application context to reason about in a CLI; instant startup; fully visible dependency graph | No DI conveniences |
| Fixed thread pool | Virtual threads | Java 17 target | Marginally less efficient at high fan-out |
| Small hand-written baseline app | Fully generated app | Brownfield needs a real codebase to reason about | Two package roots now coexist |
| Retain failing run journals | Commit only clean runs | A system that only ever succeeds has not demonstrated its guardrails work | A casual reader may mistake them for defects |

---

## 4. What testing revealed that review did not

Five defects reached a live run despite passing review and unit tests. Each is
worth naming because the *class* of defect matters more than the instance.

**A retry that could not succeed.** Attempt 2 completed 0.04 seconds after
attempt 1, replaying a cached failure. Unit tests passed — they tested that retry
*happened*, not that it *could differ*. Only journal timestamps in a real run
exposed it. (The journal from that run was removed along with the defective code;
the corrected behaviour is covered by `ExecutorTest` and `TestAgentTest`.)

**A policy rule that could not match.** `CONV-004` reported "0 of 2 matches" on
compliant content because rules scanned the raw JSON response, where newlines are
escaped, defeating `(?m)^` anchors. Rules now read files from disk.

**An infinite approval loop.** Node-level and policy-level approvals resolved
against the same event with no way to distinguish them, so a policy hold
re-parked on every resume. Approvals are now scoped.

**A containment rule that contained nothing.** `CHG-002` permitted agents to
write into `target-app/src/`, a compiled source tree. Generated tests referencing
classes that were never generated produced 172 compile errors and broke the whole
repository build. The rule passed the entire time — it governed *where* code went,
not whether that location was safe. Agents now write only to `generated/`, and an
integration test against the real `policies.yaml` reproduces the incident.

**A control declared but never invoked.** The executor decided pass/fail from
exit gates alone and never called the policy engine. Twenty rules existed in
configuration with nothing reading them at execution time.

Three of those five share one shape: **a control that was declared but not
enforced.** The fifth adds a variant worth separating — a control that *was*
enforced, correctly, against the wrong property. Both recurrences are discussed
in `docs/ENGINEERING_SUMMARY.md`.

---

## 5. What a further two weeks would add

In priority order:

1. Promote, compile, and test generated code as an exit gate — closes the
   largest correctness gap and restores meaningful coverage enforcement
2. Feed human clarification back into re-planning — completes the ambiguous
   scenario
3. AST-based policy matching, or integrate a real linter as a gate
4. Journal snapshotting — removes the linear replay limit
5. Testcontainers for `target-app` integration tests
6. SCA and secret scanning as gates, replacing illustrative regex rules
7. Rate limiting on `POST /shorten`
8. Constrain agent package roots, not just directories
