# Component Design

## Overview
Layered architecture with REST controllers, service layer, and JPA persistence.

## Components

### 1. REST Layer
- **ShortenController**: Handles POST /api/shorten
- **RedirectController**: Handles GET /{shortCode}
- **StatsController**: Handles GET /api/stats/{shortCode}

### 2. Service Layer
- **UrlShortenerService**: Core business logic
  - generateShortCode(): Creates unique 6-character alphanumeric codes
  - shortenUrl(originalUrl): Idempotent - returns existing code if URL already shortened
  - resolveShortCode(shortCode): Retrieves original URL and increments click count
  - getStats(shortCode): Returns statistics

### 3. Persistence Layer
- **UrlMappingRepository**: Spring Data JPA repository
- **UrlMapping Entity**: 
  - id (Long, PK)
  - shortCode (String, unique index)
  - originalUrl (String, index for idempotent lookup)
  - clickCount (Long, default 0)
  - createdAt (Timestamp)
  - lastAccessedAt (Timestamp, nullable)

### 4. Exception Handling
- **GlobalExceptionHandler**: Centralized error handling
- **ShortCodeNotFoundException**: Custom exception for 404 scenarios

## Data Flow

### Shorten Flow
1. Controller receives POST with {"url": "..."}
2. Service checks if URL exists (idempotent behavior)
3. If new: generate short code, persist mapping
4. Return {"shortCode": "...", "shortUrl": "http://host/{code}", "originalUrl": "..."}

### Redirect Flow
1. Controller receives GET /{shortCode}
2. Service retrieves mapping, increments clickCount, updates lastAccessedAt
3. Controller returns 302 with Location header
4. If not found: throw ShortCodeNotFoundException -> 404

### Stats Flow
1. Controller receives GET /api/stats/{shortCode}
2. Service retrieves mapping
3. Return {"shortCode": "...", "originalUrl": "...", "clickCount": N, "createdAt": "...", "lastAccessedAt": "..."}

## Technology Choices
- Spring Boot Starter Web: REST endpoints
- Spring Boot Starter Data JPA: Persistence
- H2 Database: In-memory storage
- Lombok: Reduce boilerplate
- Bean Validation: Input validation