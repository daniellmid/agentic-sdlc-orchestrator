# generated/

This directory holds agent output from orchestrator runs.

It is deliberately **not** part of the Gradle build — `settings.gradle` never
references it, and no build task compiles or tests anything under it. A run
that generates tests for classes it never generated once broke the repository
build entirely (172 compile errors, manual recovery); containment is the fix.
The disclosed consequence: generated code is neither compiled nor
coverage-measured during a run. Promoting reviewed output into `target-app/`,
the real Gradle module, is a separate, deliberate step outside the
orchestrator.

## Layout

Each subdirectory is one run id, corresponding exactly to `runs/<runId>/run.jsonl`:

```
generated/<runId>/...
runs/<runId>/run.jsonl
```

The directory name matches the run id exactly, so the mapping between a run's
journal and its output needs no explanation — every artifact's provenance is
structural, not something a reader has to reconstruct from content or
guesswork.

`unattributed/` holds files whose originating run could not be determined
from the journals or cache — see below.

## Namespace collision (why per-run scoping exists)

Before this fix, every run wrote into the same flat `generated/` namespace.
Three runs of the same scenario collided: later runs silently overwrote
earlier runs' files at the same path. Three artifacts are unrecoverable as
files for exactly this reason — their content survives only inside
`cache/*.json`, because a later run's write clobbered them on disk before
per-run scoping existed:

| Path (collided) | Lost content from | Overwritten by (currently in `generated/`) |
|---|---|---|
| `target-app/architecture/component-design.md` | greenfield's architecture node | brownfield's impact-analysis node — now `0da61023.../architecture/component-design.md`* |
| `target-app/README.md` | greenfield's release node, then brownfield's release node | ambiguous's release node — now `0da61023.../README.md` |
| `target-app/RELEASE_CHECKLIST.md` | greenfield's release node, then brownfield's release node | ambiguous's release node — now `0da61023.../RELEASE_CHECKLIST.md` |

\* brownfield's `component-design.md` is at `d8d37ecb-c003-4090-abf6-13d0d8088cfd/architecture/component-design.md`, not `0da61023.../`; the overwritten greenfield version is gone, full stop — there was never a second copy to relocate.

This is the concrete justification for per-run scoping: `generated/<runId>/`
makes this class of silent data loss structurally impossible. Two runs of the
same scenario now write to disjoint directories by construction.

## `unattributed/`

Nine files could not be traced to any of the three committed runs by exact
`contentHash` match against `runs/*/run.jsonl`, nor by content match against
any `cache/*.json` entry. They are not deletion candidates — their origin is
simply unknown, not confirmed-orphaned — so they're kept, unmodified, under
`unattributed/`:

- `RISK_REGISTER.md`, `api-specification.yaml`, `domain-model.md`
- `docs/api-spec.yaml`, `docs/component-design.md`, `docs/openapi.yaml`
- `test-com-urlshortener/service/UrlServiceIntegrationTest.java`
- `test-com-urlshortener/service/UrlServiceTest.java`
- `test-com-urlshortener/service/UrlShortenerServiceIntegrationTest.java`

The three `test-com-urlshortener/service/` files reference classes
(`ShortenedUrl`, `InvalidUrlException`, `UrlNotFoundException`) that don't
match any hash-confirmed implementation output from the three committed
runs — they are most likely output from a run whose journal and cache
entries were removed during earlier cleanup, but that is inference, not a
confirmed match, so they stay.
