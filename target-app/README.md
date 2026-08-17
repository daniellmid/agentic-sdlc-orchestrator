# URL Shortener Service

## Overview
A Spring Boot 3.x REST API that generates short codes for long URLs, tracks click counts, and provides redirect and statistics endpoints.

## Technology Stack
- **Runtime**: Java 17
- **Framework**: Spring Boot 3.x
- **Build Tool**: Gradle
- **Database**: H2 (in-memory)
- **Persistence**: JPA/Hibernate

## Architecture
Three-tier layered architecture:
- **Controller Layer**: REST endpoints for shortening, redirecting, and statistics
- **Service Layer**: Business logic for short code generation, validation, and click tracking
- **Repository Layer**: JPA data access with atomic operations

## Domain Model
`UrlMapping` entity with:
- `shortCode`: 6-character alphanumeric (a-z, A-Z, 0-9), unique indexed
- `longUrl`: Original URL (max 2048 chars, http/https only)
- `clickCount`: Atomic increment counter
- `createdAt`: Immutable timestamp

## Key Design Decisions

### Short Code Generation (requirements-decision-3, requirements-decision-4)
- **Format**: 6-character case-sensitive alphanumeric
- **Method**: Random generation with collision retry (max 5 attempts)
- **Collision Handling**: Uses `existsByShortCode()` check before insert

### URL Handling (requirements-decision-2)
- **Deduplication**: Same long URL generates NEW short codes each time
- **Validation**: Requires http:// or https:// scheme, max 2048 characters

### Click Tracking (architecture-decision-2, implementation-decision-1)
- **Atomicity**: Database-level increment via `@Modifying` JPQL UPDATE
- **Race Conditions**: Prevented by row-level locking in UPDATE statement

### Redirect Behavior (requirements-decision-1)
- **Status Code**: 302 (temporary) instead of 301 (permanent)
- **Rationale**: Allows URL changes and preserves click tracking

### Statistics (requirements-decision-0)
- **Tracked Metrics**: Click count and creation timestamp only
- **Not Tracked**: IP addresses, user agents, geographic data, referrers

## HTTP API Endpoints

### POST /api/shorten
- **Request**: `{"longUrl": "https://example.com/very/long/path"}`
- **Response**: `{"shortUrl": "http://localhost:8080/abc123"}` (201 Created)
- **Errors**: 400 Bad Request for invalid URLs

### GET /{shortCode}
- **Response**: 302 redirect to long URL
- **Side Effect**: Atomically increments click count
- **Errors**: 404 Not Found if code doesn't exist

### GET /api/stats/{shortCode}
- **Response**: `{"longUrl": "...", "clickCount": 42, "createdAt": "2024-01-15T10:30:00Z"}` (200 OK)
- **Errors**: 404 Not Found if code doesn't exist

## Database Schema
```sql
CREATE TABLE url_mappings (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  short_code VARCHAR(6) NOT NULL UNIQUE,
  long_url VARCHAR(2048) NOT NULL,
  click_count BIGINT NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL
);
CREATE UNIQUE INDEX idx_short_code ON url_mappings(short_code);
```

## Build & Run
```bash
./gradlew bootRun
```
Service runs on `http://localhost:8080`

## Testing
```bash
./gradlew test
```

## Limitations & Assumptions
1. **H2 In-Memory**: Data lost on restart, no persistence layer
2. **No Authentication**: All endpoints publicly accessible
3. **No Rate Limiting**: Vulnerable to abuse/DoS
4. **Single Instance**: No distributed coordination for short code uniqueness
5. **No Expiration**: Short codes never expire or get recycled
6. **No Custom Codes**: Users cannot specify their own short codes
7. **No Deletion**: No API to remove or update URL mappings
8. **Collision Retry Limit**: Fails after 5 collisions (probability ~10^-9 with 6 alphanumeric chars)
9. **No URL Normalization**: `example.com` and `example.com/` treated as different URLs
10. **No Malicious URL Filtering**: Does not check against phishing/malware databases