# Component Design: URL Shortener Enhancement

## System Overview
Extends existing URL shortener with custom aliases and expiration capabilities.

## Components

### 1. REST API Layer
**Responsibility**: HTTP endpoint handling
- `UrlShortenController`: POST /api/urls (create), GET /{alias} (redirect)
- Request/Response DTOs: `CreateUrlRequest`, `CreateUrlResponse`, `ExpiredLinkResponse`
- Validation: alias format, expiration timestamp validity

### 2. Service Layer
**Responsibility**: Business logic orchestration
- `UrlShortenerService`:
  - `createShortUrl(originalUrl, customAlias, expiresAt)`: validates alias, generates if needed, persists
  - `resolveAlias(alias)`: retrieves URL, checks expiration, returns target or throws ExpiredException
  - `generateAlias()`: existing auto-generation logic (6-char alphanumeric)
- `AliasValidator`: enforces lowercase normalization, character set [a-z0-9-], length ≤50

### 3. Data Access Layer
**Responsibility**: Persistence operations
- `UrlMappingRepository` (Spring Data JPA):
  - `findByAliasIgnoreCase(String)`: case-insensitive lookup
  - `existsByAliasIgnoreCase(String)`: collision detection
- `UrlMapping` entity: id, originalUrl, alias, expiresAt, createdAt

### 4. Exception Handling
- `ExpiredLinkException`: mapped to HTTP 410
- `AliasConflictException`: mapped to HTTP 409
- `GlobalExceptionHandler`: consistent error responses

## Data Flow
### Create Flow
1. Controller receives CreateUrlRequest
2. Validator normalizes alias to lowercase, checks format
3. Service checks uniqueness via repository
4. If no alias provided, generate via existing algorithm
5. Persist UrlMapping with expiresAt (nullable)
6. Return shortened URL

### Redirect Flow
1. Controller receives GET /{alias}
2. Service queries repository (case-insensitive)
3. If not found: HTTP 404
4. If found but expiresAt < now: throw ExpiredLinkException → HTTP 410
5. If valid: HTTP 302 redirect to originalUrl

## Database Schema Extension
```sql
ALTER TABLE url_mapping ADD COLUMN alias VARCHAR(50);
ALTER TABLE url_mapping ADD COLUMN expires_at TIMESTAMP;
CREATE INDEX idx_expires_at ON url_mapping(expires_at);
ALTER TABLE url_mapping ADD CONSTRAINT uk_alias UNIQUE(alias);
```

## Key Patterns
- **Repository Pattern**: abstracts H2 data access
- **Service Facade**: encapsulates business rules
- **DTO Pattern**: decouples API contracts from domain
- **Exception Translation**: domain exceptions → HTTP status codes