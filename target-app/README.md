# URL Shortener Service

## Overview
A Spring Boot 3.x application that shortens URLs, tracks click events, and provides analytics.

## Technology Stack
- **Language**: Java 17
- **Framework**: Spring Boot 3.x
- **Build Tool**: Gradle
- **Database**: H2 (file-based persistence)
- **Code Generation**: Random 6-character base62 with collision retry

## Core Features
1. **URL Shortening**: Accepts long URLs, returns shortened versions
2. **Redirect**: 302 temporary redirect from short code to original URL
3. **Click Tracking**: Asynchronous event recording (IP, User-Agent, timestamp)
4. **Analytics**: Per-code click statistics with first/last click timestamps
5. **Deduplication**: Optional reuse of existing short codes for identical long URLs

## Configuration
Set `app.shortener.baseUrl` in `application.properties` to your deployment domain:
```properties
app.shortener.baseUrl=https://short.example.com
```

## API Endpoints
- `POST /api/shorten` - Create short URL (request body: `{"longUrl": "..."}`, response: short URL string)
- `GET /{code}` - Redirect to original URL (302 status)
- `GET /api/stats/{code}` - Retrieve click statistics

## Database Schema
- **ShortenedUrl**: `id`, `shortCode` (unique indexed), `longUrl`, `createdAt`
- **ClickEvent**: `id`, `shortCode` (composite indexed with `clickedAt`), `ipAddress`, `userAgent`, `clickedAt`

## Operational Characteristics
- **Collision Handling**: Up to 3 retry attempts with 100ms backoff (architecture-decision-0)
- **Click Recording**: Non-blocking async writes to separate thread pool (architecture-decision-1)
- **Proxy Support**: X-Forwarded-For header parsing for client IP extraction (implementation-decision-2)
- **Data Persistence**: File-based H2 survives restarts (requirements-decision-0)

## Known Limitations
1. **Code Space Exhaustion**: 62^6 ≈ 56B codes; no monitoring for depletion threshold
2. **Click Analytics Accuracy**: Async recording may lose events on JVM crash before commit
3. **Reverse Proxy Dependency**: IP tracking assumes `X-Forwarded-For` presence; direct access yields proxy IP
4. **Single-Node Design**: H2 file mode prevents horizontal scaling without migration
5. **URL Deduplication Race**: Concurrent identical requests may create duplicate codes (optional feature)
6. **No TTL/Expiration**: Short URLs never expire; unbounded database growth
7. **Base URL Externalization**: Incorrect `baseUrl` config produces unusable short URLs
8. **302 vs 301**: Temporary redirects prevent browser caching, increasing load (requirements-decision-1)

## Build & Run
```bash
./gradlew bootRun
# Or build JAR:
./gradlew build
java -jar build/libs/url-shortener-0.0.1-SNAPSHOT.jar
```

## Testing
Unit and integration tests cover:
- Code generation collision scenarios
- Async click tracking verification
- Stats aggregation correctness
- Exception handling for missing codes

## Future Enhancements
- Custom short code aliases
- Expiration policies with TTL
- PostgreSQL/MySQL production database
- Rate limiting per IP
- Admin dashboard for URL management