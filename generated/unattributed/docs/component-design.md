# Component Design

## System Architecture

### Layer Structure
```
Presentation Layer (REST Controllers)
    |
Service Layer (Business Logic)
    |
Persistence Layer (JPA Repositories)
    |
Data Layer (H2 Database)
```

## Core Components

### 1. UrlShortenerController
- **Responsibility**: REST API endpoints
- **Endpoints**:
  - POST /api/shorten - Create short URL
  - GET /{shortCode} - Redirect to original URL
  - GET /api/stats/{shortCode} - Retrieve statistics
- **Dependencies**: UrlService, StatsService

### 2. UrlService
- **Responsibility**: URL shortening business logic
- **Operations**:
  - shortenUrl(String longUrl): ShortUrlResponse
  - getOriginalUrl(String shortCode): String
  - generateShortCode(): String (6-char alphanumeric)
  - validateUrl(String url): boolean
- **Dependencies**: UrlRepository, ShortCodeGenerator

### 3. StatsService
- **Responsibility**: Analytics tracking and retrieval
- **Operations**:
  - recordRedirect(String shortCode, RedirectEvent event): void
  - getStats(String shortCode): UrlStats
- **Dependencies**: RedirectEventRepository, UrlRepository

### 4. ShortCodeGenerator
- **Responsibility**: Generate unique short codes
- **Algorithm**: SecureRandom alphanumeric [a-zA-Z0-9], 6 chars
- **Collision**: Retry up to 5 times, exponential backoff

### 5. UrlRepository (JPA)
- **Entity**: ShortenedUrl
- **Fields**: id, shortCode (indexed, unique), originalUrl, createdAt
- **Operations**: findByShortCode, save, existsByShortCode

### 6. RedirectEventRepository (JPA)
- **Entity**: RedirectEvent
- **Fields**: id, shortCode, accessedAt, userAgent, referer
- **Operations**: save, countByShortCode, findByShortCode

## Data Model

### ShortenedUrl Table
- id: BIGINT (PK, auto-increment)
- short_code: VARCHAR(10) (UNIQUE, indexed)
- original_url: VARCHAR(2048)
- created_at: TIMESTAMP

### RedirectEvent Table
- id: BIGINT (PK, auto-increment)
- short_code: VARCHAR(10) (FK to shortened_url, indexed)
- accessed_at: TIMESTAMP
- user_agent: VARCHAR(512)
- referer: VARCHAR(2048)

## Cross-Cutting Concerns

### Error Handling
- GlobalExceptionHandler with @ControllerAdvice
- Custom exceptions: UrlNotFoundException, InvalidUrlException
- Standard JSON error responses

### Validation
- URL format: Must start with http:// or https://
- Max URL length: 2048 characters
- Short code: 6 alphanumeric characters

### Configuration
- application.yml: H2 file-based config, JPA settings
- @ConfigurationProperties for customizable values (code length, retry attempts)