# URL Shortener Service - Release Candidate

## Overview
Spring Boot 3.x REST service for URL shortening with custom alias and expiration support.

**Tech Stack:** Java 17, Spring Boot 3.x, Gradle, H2 (in-memory)

## Key Features
- Auto-generated 8-char UUIDs or user-defined aliases (alphanumeric + hyphen, max 50 chars)
- Optional link expiration with absolute timestamps
- Case-insensitive alias matching with lowercase normalization
- HTTP 410 Gone for expired links with ISO 8601 timestamp metadata

## Critical Implementation Decisions

### Alias Validation (requirements-decision-0, impact-analysis-decision-0)
- **Normalization:** All aliases converted to lowercase before storage
- **Allowed characters:** [a-z0-9-]{1,50}
- **Uniqueness:** DB UNIQUE constraint + case-insensitive pre-check (existsByAliasIgnoreCase)

### Expiration Handling (requirements-decision-1, implementation-decision-1)
- **Storage:** Nullable `expiresAt` column (Instant)
- **Validation:** In-memory timestamp comparison on redirect: `expiresAt.isBefore(Instant.now())`
- **Expired links:** Retained in database, return HTTP 410 with JSON body containing expiration timestamp

### Auto-Generation Collision Avoidance (implementation-decision-3)
- **Strategy:** Retry loop (max 10 attempts) with case-insensitive existence check
- **Alias format:** First 8 chars of UUID v4
- **Failure mode:** HTTP 500 after 10 collisions (ApplicationException)

## Database Schema (requirements-decision-2)
```
Table: shortened_url
- id (PK, auto-increment)
- original_url (VARCHAR, NOT NULL)
- alias (VARCHAR(50), UNIQUE, NOT NULL)
- expires_at (TIMESTAMP, NULLABLE, INDEXED)
- created_at (TIMESTAMP, NOT NULL)
```

## API Contract Highlights (architecture-decision-0, architecture-decision-2)
- **Path parameters:** Accept mixed-case input (e.g. `/r/MyAlias`), normalize internally
- **Response bodies:** Omit `expiresAt` field when null (not serialized)
- **Error responses:** Structured JSON with `errorCode`, `message`, optional `expiredAt`

## Known Limitations
1. **H2 in-memory database:** Data lost on restart, unsuitable for production
2. **No distributed uniqueness:** Race conditions possible under concurrent alias creation
3. **10-attempt retry cap:** Random alias generation may fail in collision storms (unlikely with 62^8 space)
4. **No expiration cleanup:** Expired records accumulate indefinitely
5. **Case-insensitive queries:** Performance depends on DB collation; H2 may require LOWER() function
6. **No rate limiting:** Vulnerable to alias exhaustion attacks
7. **Expiration check race:** `Instant.now()` evaluated in-app, not DB; clock skew risk in distributed deployments

## Build & Run
```bash
./gradlew bootRun  # Starts on port 8080
./gradlew test     # Unit + integration tests
```

## Production Readiness Gaps
- Replace H2 with PostgreSQL/MySQL (case-insensitive collation: `CITEXT` or `utf8mb4_unicode_ci`)
- Add scheduled cleanup job for expired links (requirements-decision-1 deferred decision)
- Implement distributed lock for alias generation (e.g., Redis SETNX)
- Add observability: metrics for collision rate, expiration hit rate, alias generation latency
- Configure connection pooling and transaction timeout

## Testing Coverage
- ✓ Alias normalization (uppercase → lowercase)
- ✓ Custom alias uniqueness conflict (HTTP 409)
- ✓ Expiration boundary (just-expired vs. future)
- ✓ Case-insensitive redirect (`/r/ABC` == `/r/abc`)
- ✗ Concurrent alias creation race conditions
- ✗ UUID collision retry exhaustion
- ✗ Clock skew impact on expiration

## Deployment Checklist
See RELEASE_CHECKLIST.md
