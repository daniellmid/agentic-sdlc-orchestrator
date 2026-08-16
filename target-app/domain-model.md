# Domain Model

## Entities

### UrlMapping
- `id`: Long (primary key)
- `shortCode`: String (unique, indexed)
- `longUrl`: String (original URL)
- `createdAt`: Timestamp
- `expiresAt`: Timestamp (nullable - assumes optional expiration)
- `active`: Boolean (soft delete capability)

### ClickEvent
- `id`: Long (primary key)
- `shortCode`: String (foreign key to UrlMapping)
- `clickedAt`: Timestamp
- `ipAddress`: String (nullable - privacy consideration)
- `userAgent`: String (nullable)
- `referer`: String (nullable)

## API Endpoints (Proposed)

### POST /api/shorten
**Request:**
```json
{"url": "https://example.com/very/long/path"}
```
**Response:**
```json
{"shortCode": "abc123", "shortUrl": "http://localhost:8080/abc123"}
```

### GET /{shortCode}
**Response:** HTTP 302 redirect to long URL

### GET /api/stats/{shortCode}
**Response:**
```json
{
  "shortCode": "abc123",
  "longUrl": "https://example.com/very/long/path",
  "totalClicks": 42,
  "createdAt": "2024-01-15T10:30:00Z"
}
```

## Assumptions Made (require validation)
- Short codes are 6-character alphanumeric (base62)
- No authentication for basic operations
- H2 in file-based mode for persistence across restarts
- Stats show aggregate click count only
- 302 temporary redirect chosen over 301
- Collision handling via retry with new code generation