# Component Design: URL Shortener

## Architecture Overview
Layered architecture with clear separation of concerns:
- **REST Controllers** (presentation layer)
- **Service Layer** (business logic)
- **Repository Layer** (data access)
- **Entity Models** (domain)

## Core Components

### 1. UrlShortenerController
- `POST /api/shorten` - Creates shortened URL
- `GET /{code}` - Redirects to original URL
- `GET /api/stats/{code}` - Returns click statistics

### 2. UrlShortenerService
- `shortenUrl(String longUrl)` - Generates short code, handles collisions
- `resolveCode(String code)` - Retrieves original URL
- `recordClick(String code, ClickMetadata)` - Stores click event
- `getStats(String code)` - Aggregates click statistics

### 3. CodeGeneratorService
- `generate()` - Produces random 6-char base62 codes
- `validateCode(String)` - Ensures code format compliance

### 4. Repositories
- `ShortenedUrlRepository extends JpaRepository<ShortenedUrl, Long>`
- `ClickEventRepository extends JpaRepository<ClickEvent, Long>`

### 5. Entities
- **ShortenedUrl**: id, shortCode (unique index), longUrl, createdAt
- **ClickEvent**: id, shortCode, clickedAt, ipAddress, userAgent

## Data Flow

### Shorten Flow
1. Controller validates input URL
2. Service checks if URL already exists (optional deduplication)
3. Generate code, retry on collision (max 3 attempts)
4. Persist ShortenedUrl entity
5. Return short URL: `{baseUrl}/{code}`

### Redirect Flow
1. Controller extracts code from path
2. Service queries ShortenedUrl by code
3. If found, record ClickEvent asynchronously
4. Return 302 redirect to longUrl
5. If not found, return 404

### Stats Flow
1. Controller receives code
2. Service queries ClickEvent records by code
3. Aggregate count, first/last click timestamps
4. Return statistics DTO

## Key Design Decisions
- **No authentication**: Public API for MVP
- **No expiration**: Links permanent unless manually deleted
- **Async click tracking**: Non-blocking redirect response
- **Single-node deployment**: H2 file-based sufficient for prototype
- **No custom codes**: Auto-generation only for simplicity