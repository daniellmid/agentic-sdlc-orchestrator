# ADR-001: In-Memory Caching for URL Lookups

## Status
Proposed

## Context
The requirement "make the shortener faster" lacks specific performance targets, but read-path optimization (GET /{shortCode}) is the most common performance concern for URL shorteners. The 80/20 rule suggests a small subset of URLs receive the majority of traffic.

**Constraints**:
- Must use H2 database (no external cache like Redis)
- Java 17 + Spring Boot 3.x stack
- Single-node deployment implied (no distributed caching)

**Upstream decisions**:
- requirements-decision-2: Listed optimization targets as open questions
- requirements-decision-3: Proposed caching as a potential area

## Decision
Implement in-process caching using Spring Cache abstraction with Caffeine as the provider.

### Cache Configuration
- **Scope**: Application-scoped (single JVM)
- **Size**: 10,000 entries maximum
- **TTL**: 1 hour
- **Eviction**: LRU (Least Recently Used)
- **Pattern**: Cache-aside for reads, write-through for creates

### Cache Key Strategy
- Key: `shortCode` (String)
- Value: Complete `UrlMapping` entity
- Invalidation: On URL creation (same shortCode) or manual eviction

## Rationale

### Why Caffeine?
- High-performance, low-overhead in-memory cache
- Native Spring Boot integration
- No external dependencies (aligns with H2 constraint)
- Proven for read-heavy workloads

### Why Cache-Aside Pattern?
- Lazy loading reduces memory for cold URLs
- Database remains source of truth
- Simple invalidation logic
- Cache misses don't break functionality

### Why 10,000 Entry Limit?
- Conservative estimate for typical URL shortener
- ~1-2 MB memory footprint (approximate)
- Covers hot URLs without exhausting heap
- Adjustable based on profiling

## Consequences

### Positive
- **Expected**: 10-50x latency reduction for cached URLs (cache hit: ~1-5ms vs database: 10-50ms)
- **Expected cache hit rate**: 70-90% for typical Zipfian distribution
- Reduced database load
- No infrastructure changes required

### Negative
- Slightly stale data possible (1-hour TTL)
- Memory overhead (~2MB for 10k entries)
- Cache warming required after restart (initial slower performance)
- No cache sharing across instances (if deployed multi-node)

### Risks
- If hot set > 10,000 URLs, cache thrashing possible
- Requires monitoring to validate hit rate assumption

## Validation Required
- Confirm read-path is the optimization target
- Validate 1-hour staleness is acceptable
- Profile actual memory usage under load
- Measure baseline performance before implementation

## Alternatives Considered

### 1. No Caching (Database Only)
- Rejected: Unlikely to meet "faster" requirement without other major optimizations

### 2. Database Query Caching
- Rejected: Less control, H2 query cache limited

### 3. Larger Cache (100k+ entries)
- Deferred: Start conservative, scale based on metrics

## Notes
- This ADR assumes single-node deployment; distributed caching requires architecture change
- Performance targets are placeholders pending stakeholder clarification
- Implementation should include cache metrics (hits, misses, evictions)