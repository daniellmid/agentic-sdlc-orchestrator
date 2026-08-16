# URL Shortener Requirements Specification

## Core Features

### 1. Shorten Endpoint
- Accept a long URL and return a shortened code/URL
- **Ambiguities:**
  - What is the shortened URL format? (domain + code?)
  - What character set for the short code? (alphanumeric, case-sensitive?)
  - What is the code length? (fixed or variable?)
  - How to handle duplicate long URLs? (return existing or create new?)
  - Input validation rules for long URLs?
  - Maximum URL length accepted?
  - Authentication/authorization required?
  - Rate limiting needed?

### 2. Redirect Endpoint
- Accept a short code and redirect to the original long URL
- **Ambiguities:**
  - HTTP status code for redirect? (301 permanent vs 302 temporary vs 307/308?)
  - Behavior for non-existent codes? (404, custom error page?)
  - Behavior for expired/deactivated links?
  - Should redirect be tracked before or after response?

### 3. Stats Endpoint
- Provide statistics for shortened URLs
- **Ambiguities:**
  - What metrics to track? (click count, timestamps, referrers, user agents, geography?)
  - Stats scope: per short code, global, or both?
  - Authentication required to view stats?
  - Real-time or eventual consistency acceptable?
  - Data retention period for analytics?
  - Aggregation level (hourly, daily)?

## Non-Functional Requirements (Unspecified)
- Concurrency handling for collision prevention
- Link expiration policy (time-based, usage-based, or permanent?)
- Custom short codes vs auto-generated only
- HTTPS enforcement
- Data persistence guarantees
- Performance targets (latency, throughput)
- Monitoring and logging strategy

## Technical Context
- Platform: Java 17, Spring Boot 3.x
- Build: Gradle
- Database: H2 (in-memory or file-based?)
- Deployment model unspecified