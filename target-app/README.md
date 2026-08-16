# URL Shortener Service

## Overview
Spring Boot 3.x REST API for URL shortening with H2 in-memory database.

## Technology Stack
- Java 17
- Spring Boot 3.x
- Gradle
- H2 Database (in-memory)
- Base62 encoding for short codes

## API Endpoints

### Shorten URL
```
POST /api/shorten
Content-Type: application/json

{"url": "https://example.com/long-path"}
```
Returns 201 with `{"shortUrl": "http://localhost:8080/abc1234", "shortCode": "abc1234"}`

### Redirect
```
GET /{shortCode}
```
Returns 302 redirect to original URL. Increments access count.

### Statistics
```
GET /api/stats/{shortCode}
```
Returns JSON with accessCount, createdAt, lastAccessedAt, originalUrl.

## Building & Running
```bash
./gradlew clean build
./gradlew bootRun
```
Service runs on http://localhost:8080

## Key Implementation Details
- **Short Code Generation**: 7-character Base62 (SecureRandom), ~3.5 trillion combinations
- **Collision Handling**: Retry up to 5 times on duplicate short code
- **Access Tracking**: Atomic increment via @Transactional service method
- **URL Validation**: Regex for http/https with basic domain structure
- **Duplicate URLs**: Always creates new short code (no deduplication)

## Database Schema
```
UrlMapping:
  id (Long, PK)
  shortCode (String, unique index)
  originalUrl (String)
  accessCount (Long)
  createdAt (Instant)
  lastAccessedAt (Instant)
```

## Known Limitations
1. **In-Memory Only**: H2 data lost on restart (no persistence configuration)
2. **Single Instance**: No distributed coordination for short code generation
3. **Hardcoded Base URL**: localhost:8080 in buildShortUrl() method
4. **No Expiration**: URLs never expire or get cleaned up
5. **No Rate Limiting**: Vulnerable to abuse/exhaustion attacks
6. **No Custom Aliases**: Cannot specify custom short codes
7. **No URL Deduplication**: Same URL shortened multiple times creates duplicate entries
8. **Basic URL Validation**: Accepts only http/https, rejects other valid schemes
9. **No HTTPS**: Service runs on HTTP only
10. **Race Condition Risk**: Access count updates may lose increments under high concurrency

## Error Handling
- 400: Invalid URL format
- 404: Short code not found
- 500: Failed to generate unique short code after 5 retries

## Testing
H2 console available at http://localhost:8080/h2-console (if enabled in application.properties)

## Production Readiness
**NOT PRODUCTION-READY**: See RELEASE_CHECKLIST.md and RISK_REGISTER.md before deployment.