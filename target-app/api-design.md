# URL Shortener API Design

## Endpoints

### POST /shorten
Create a short URL.

**Request:**
```json
{
  "url": "https://example.com/very/long/path"
}
```

**Response (201 Created):**
```json
{
  "shortCode": "abc123",
  "shortUrl": "http://localhost:8080/abc123",
  "originalUrl": "https://example.com/very/long/path"
}
```

**Error Responses:**
- 400 Bad Request: Invalid URL format
- 500 Internal Server Error: Short code generation failure

---

### GET /{shortCode}
Redirect to the original URL.

**Response:**
- 302 Found: Redirects to original URL with Location header
- 404 Not Found: Short code does not exist

---

### GET /stats/{shortCode}
Retrieve statistics for a short URL.

**Response (200 OK):**
```json
{
  "shortCode": "abc123",
  "originalUrl": "https://example.com/very/long/path",
  "clickCount": 42,
  "createdAt": "2024-01-15T10:30:00Z"
}
```

**Error Response:**
- 404 Not Found: Short code does not exist

---

## Data Model

### UrlMapping Entity
```
id: Long (primary key)
shortCode: String (unique, indexed)
originalUrl: String
clickCount: Long
createdAt: Timestamp
```

## Assumptions Made for API Design
- Using 302 (temporary) redirect rather than 301 (permanent) to allow stat tracking
- Short codes are 6-character alphanumeric (case-sensitive): ~56 billion combinations
- Click count is the only tracked statistic (no timestamps per click, user agents, etc.)
- No authentication or authorization required
- No URL expiration
- Duplicate long URLs generate different short codes each time
- Base URL for short links is http://localhost:8080