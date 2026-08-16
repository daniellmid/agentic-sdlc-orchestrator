# URL Shortener Service

## Overview
A Spring Boot 3.x REST API service that creates short codes for long URLs and tracks redirect statistics.

## Technology Stack
- **Language**: Java 17
- **Framework**: Spring Boot 3.x
- **Build**: Gradle
- **Database**: H2 (file-based persistence)
- **Storage Location**: `./data/urlshortener.mv.db`

## API Endpoints

### 1. Shorten URL
**POST** `/api/shorten`

**Request**:
```json
{
  "url": "https://example.com/very/long/path"
}
```

**Response** (201 Created):
```json
{
  "shortCode": "aB3xY9",
  "originalUrl": "https://example.com/very/long/path"
}
```

### 2. Redirect
**GET** `/{shortCode}`

**Response**: 302 redirect to original URL

### 3. Statistics
**GET** `/api/stats/{shortCode}`

**Response** (200 OK):
```json
{
  "shortCode": "aB3xY9",
  "originalUrl": "https://example.com/very/long/path",
  "clickCount": 42,
  "createdAt": "2025-01-15T10:30:00",
  "lastAccessedAt": "2025-01-20T14:22:15"
}
```

## Data Model

### ShortenedUrl Table
- `id` (Long, primary key)
- `shortCode` (String, unique, 6 chars)
- `originalUrl` (String, max 2048 chars)
- `createdAt` (LocalDateTime)

### RedirectEvent Table
- `id` (Long, primary key)
- `shortenedUrlId` (Long, foreign key)
- `timestamp` (LocalDateTime)
- `userAgent` (String, nullable)
- `referer` (String, nullable)

## URL Validation Rules
1. Must start with `http://` or `https://`
2. Maximum length: 2048 characters
3. Must match basic URL format pattern
4. Cannot be null or blank

## Short Code Generation
- **Length**: 6 characters
- **Character Set**: `[a-zA-Z0-9]` (62 possible characters)
- **Collision Handling**: Retry generation on duplicate detection
- **Theoretical Capacity**: ~56 billion unique codes

## Build and Run

```bash
# Build
./gradlew build

# Run
./gradlew bootRun

# Run tests
./gradlew test
```

## Configuration
Default application properties:
- **Server Port**: 8080
- **H2 Console**: Enabled (development only)
- **Database Mode**: AUTO_SERVER (allows concurrent access)

## Error Handling
All API errors return structured JSON:
```json
{
  "error": "Error message",
  "timestamp": "2025-01-20T10:15:30"
}
```

HTTP Status Codes:
- `400`: Invalid URL format or validation failure
- `404`: Short code not found
- `500`: Internal server error

## Production Considerations
1. **Database**: Replace H2 with production database (PostgreSQL/MySQL)
2. **Security**: Add rate limiting, input sanitization beyond validation
3. **Monitoring**: Integrate metrics collection and health checks
4. **Caching**: Consider Redis for high-traffic short codes
5. **Short Code Expiry**: No TTL implemented; consider retention policy
