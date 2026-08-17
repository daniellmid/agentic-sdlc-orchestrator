# URL Shortener Service - Release Candidate

## Overview
Spring Boot 3.x URL shortening service with in-process caching optimization.

**Stack:** Java 17, Spring Boot 3.x, Gradle, H2, Caffeine Cache

## Implemented Features
- POST /shorten: Create short URL from original URL
- GET /{shortCode}: Resolve short code to original URL (cached)
- Access count tracking via @Modifying query
- Cache-aside pattern for reads (1-hour TTL, 10K entry cap)
- Unique index on short_code column

## Architecture Highlights

### Caching Strategy (architecture-decision-0, architecture-decision-1)
- **Pattern:** Cache-aside on read path (GET /{shortCode})
- **Provider:** Caffeine (in-process)
- **Configuration:** 10,000 max entries, 1-hour expireAfterWrite, LRU eviction
- **Invalidation:** @CacheEvict on createShortUrl (write-through)

### Database Optimizations (architecture-decision-2)
- Unique index on `url_mapping.short_code`
- HikariCP connection pool (max size 10)
- Read-only transaction hints for GET operations

### Short Code Generation
- SHA-256 hash of (originalUrl + System.nanoTime())
- Base64URL encoding, first 8 characters
- Collision detection with retry prompt to caller

## Known Limitations

### 1. Cache Consistency Bug (CRITICAL)
**Issue:** `getOriginalUrl` uses `@Cacheable` but also calls `incrementAccessCount` within the cached method. Cache returns stale data on subsequent hits, bypassing access count increment.

**Impact:** Access counts underreported for cached entries (up to 1-hour stale).

**Root Cause:** implementation-decision-0 places cache at service method level; nested repository mutation not executed on cache hit.

### 2. Collision Handling (HIGH)
**Issue:** Service throws exception on collision, pushing retry logic to caller.

**Gap:** No automated retry, no exponential backoff, no collision rate monitoring.

### 3. In-Process Cache Limitations (MEDIUM)
**Issue:** Single-instance cache (Caffeine) does not share state across horizontally scaled instances.

**Impact:** 
- Cache warming required per instance
- Uneven cache hit rates across replicas
- No cache coherence in multi-node deployment

**Mitigation Path:** Requires distributed cache (Redis/Memcached) - not in current scope.

### 4. Performance Metrics Gap (MEDIUM)
**Issue:** No quantified performance targets in requirements (requirements-decision-2, requirements-decision-3).

**Unknown:** Whether 1-hour TTL, 10K entry cap, or read-optimization priority align with actual usage patterns.

### 5. H2 Database Production Readiness (HIGH)
**Issue:** H2 is in-memory/embedded database; data lost on restart.

**Risk:** Not suitable for production persistence without migration to PostgreSQL/MySQL.

## Deployment Prerequisites

- Java 17 runtime
- Gradle 7.x+ (build)
- Minimum 512MB heap (cache overhead ~40MB at capacity)
- Single-instance deployment only (see limitation #3)

## Configuration

### Application Properties (application.yml)
```yaml
spring:
  cache:
    caffeine:
      spec: maximumSize=10000,expireAfterWrite=3600s
  datasource:
    hikari:
      maximum-pool-size: 10
```

## Build & Run
```bash
./gradlew clean build
java -jar build/libs/urlshortener-0.0.1-SNAPSHOT.jar
```

## Testing Gaps
- No load testing results for cache hit ratio validation
- No chaos testing for collision rate under concurrent writes
- No multi-instance deployment testing

## Next Steps (Out of Scope)
1. Fix cache consistency bug (move increment outside @Cacheable boundary)
2. Implement automated collision retry with jitter
3. Add performance metrics (cache hit rate, p95 latency)
4. Evaluate distributed cache for horizontal scaling
5. Migrate from H2 to production-grade RDBMS