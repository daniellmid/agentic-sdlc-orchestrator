# Component Design

## System Architecture

```
┌─────────────┐
│   Client    │
└──────┬──────┘
       │ HTTP/JSON
       ▼
┌─────────────────────────────────┐
│      Controller Layer           │
│  - UrlShortenerController       │
│  - RedirectController           │
│  - StatsController              │
└────────┬────────────────────────┘
         │
         ▼
┌─────────────────────────────────┐
│      Service Layer              │
│  - UrlShortenerService          │
│    • generateShortCode()        │
│    • shortenUrl()               │
│    • resolveShortCode()         │
│    • recordClick()              │
│    • getStats()                 │
└────────┬────────────────────────┘
         │
         ▼
┌─────────────────────────────────┐
│   Repository Layer              │
│  - UrlMappingRepository         │
│    (Spring Data JPA)            │
└────────┬────────────────────────┘
         │
         ▼
┌─────────────────────────────────┐
│      H2 Database                │
│  Table: url_mappings            │
│    - id (PK)                    │
│    - short_code (UNIQUE INDEX)  │
│    - long_url                   │
│    - click_count                │
│    - created_at                 │
└─────────────────────────────────┘
```

## Component Responsibilities

### Controller Layer
- **UrlShortenerController**: POST /api/shorten - validates input, delegates to service
- **RedirectController**: GET /{shortCode} - resolves code, returns 302 redirect
- **StatsController**: GET /api/stats/{shortCode} - retrieves usage statistics

### Service Layer
- **UrlShortenerService**: Core business logic
  - Generate random 6-char alphanumeric codes
  - Retry on collision (up to 5 attempts)
  - Validate URL format (http/https schemes)
  - Persist mappings with timestamp
  - Increment click count atomically

### Repository Layer
- **UrlMappingRepository**: Spring Data JPA interface
  - findByShortCode(String): Optional<UrlMapping>
  - Atomic increment for click tracking

### Domain Model
- **UrlMapping** (JPA Entity)
  - Long id (auto-generated)
  - String shortCode (unique, indexed)
  - String longUrl (max 2048 chars)
  - Long clickCount (default 0)
  - LocalDateTime createdAt

## Data Flow

### Shorten Flow
1. POST /api/shorten with {"url": "..."}
2. Validate URL format
3. Generate random 6-char code
4. Check uniqueness, retry if collision
5. Persist UrlMapping with clickCount=0
6. Return {shortCode, shortUrl, longUrl}

### Redirect Flow
1. GET /{shortCode}
2. Lookup UrlMapping by shortCode
3. If found: increment clickCount, return 302 with Location header
4. If not found: return 404

### Stats Flow
1. GET /api/stats/{shortCode}
2. Lookup UrlMapping by shortCode
3. Return {shortCode, longUrl, clickCount, createdAt}
4. If not found: return 404