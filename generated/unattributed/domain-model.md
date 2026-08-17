# URL Shortener Domain Model

## Core Entities

### ShortenedUrl
**Purpose**: Represents a mapping between a long URL and its short code

**Attributes**:
- `id`: Long - Primary key (auto-generated)
- `shortCode`: String - Unique identifier for the shortened URL
- `longUrl`: String - Original URL to redirect to
- `createdAt`: Timestamp - When the mapping was created
- `expiresAt`: Timestamp (nullable) - Optional expiration time
- `createdBy`: String (nullable) - Optional user/client identifier

**Constraints**:
- `shortCode` must be unique
- `longUrl` length TBD (assumption: max 2048 chars)
- `shortCode` length TBD (assumption: 6-8 chars)

**Assumptions**:
- Short codes are immutable once created
- Long URLs can be duplicated (no deduplication by default)

### RedirectEvent
**Purpose**: Tracks each redirect for statistics

**Attributes**:
- `id`: Long - Primary key (auto-generated)
- `shortCode`: String - Foreign key reference to ShortenedUrl
- `redirectedAt`: Timestamp - When the redirect occurred
- `userAgent`: String (nullable) - Client user agent
- `referer`: String (nullable) - HTTP referer header
- `ipAddress`: String (nullable) - Client IP (PII consideration)

**Constraints**:
- `shortCode` must reference an existing ShortenedUrl

**Assumptions**:
- Events are immutable (append-only)
- Event retention period not specified

## Aggregates

### UrlStatistics (Computed)
**Purpose**: Aggregated view of redirect events

**Attributes**:
- `shortCode`: String
- `totalClicks`: Integer - Count of redirect events
- `firstAccessedAt`: Timestamp (nullable)
- `lastAccessedAt`: Timestamp (nullable)
- `uniqueUserAgents`: Integer (optional) - Distinct user agents

**Derivation**: Computed from RedirectEvent table via queries

## Key Relationships
- ShortenedUrl (1) <-> (0..*) RedirectEvent
- One short code maps to zero or many redirect events

## Bounded Contexts
1. **URL Management**: Creating and storing shortened URLs
2. **Redirection**: Resolving short codes to long URLs
3. **Analytics**: Tracking and reporting statistics

## Invariants
- A short code can only map to one long URL at any point in time
- Redirect events can only be created for existing short codes
- Short codes cannot be reused after deletion (assumption)

## Ambiguities in Model
- Should soft-delete be supported or hard-delete?
- Should version history be maintained for URL updates?
- Should there be a URL validation entity/value object?
- Should statistics be pre-aggregated or computed on-demand?