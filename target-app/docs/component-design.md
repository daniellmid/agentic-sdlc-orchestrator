# Component Design

## Architecture Overview
Layered architecture with clear separation of concerns:
- **Controller Layer**: REST endpoints
- **Service Layer**: Business logic
- **Repository Layer**: Data access
- **Model Layer**: Domain entities

## Components

### 1. UrlShortenerController
- Handles HTTP requests for all three endpoints
- Maps to service layer operations
- Returns appropriate HTTP status codes

### 2. UrlShortenerService
- **shortenUrl()**: Generates short code, persists mapping
- **getOriginalUrl()**: Retrieves URL and increments access count
- **getStats()**: Retrieves URL statistics
- Short code generation using Base62 encoding of random long

### 3. UrlMappingRepository
- JPA repository extending JpaRepository
- Custom query methods: findByShortCode()

### 4. UrlMapping (Entity)
- Fields: id, shortCode, originalUrl, accessCount, createdAt, lastAccessedAt
- JPA annotations for H2 persistence

### 5. DTOs
- **ShortenRequest**: { "url": "string" }
- **ShortenResponse**: { "shortUrl": "string", "shortCode": "string" }
- **StatsResponse**: { "shortCode": "string", "originalUrl": "string", "accessCount": long, "createdAt": timestamp, "lastAccessedAt": timestamp }

## Key Design Decisions
- Short code: 7-character Base62 (3.5 trillion combinations)
- Collision handling: Retry generation up to 5 times
- URL validation: Basic regex pattern matching
- Duplicate URLs: Generate new short code each time
- Redirect: HTTP 302 (temporary) to allow stats tracking
- Stats endpoint: GET /api/stats/{shortCode}
- Case-sensitive short codes
- No expiration/TTL

## Error Handling
- Invalid URL: 400 Bad Request
- Short code not found: 404 Not Found
- Server errors: 500 Internal Server Error
- Standard JSON error format: { "error": "message", "timestamp": "ISO-8601" }