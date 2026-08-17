# URL Shortener Requirements Specification

## Overview
A URL shortening service that generates short codes for long URLs and provides redirection and statistics.

## Functional Requirements

### FR1: Shorten Endpoint
- Accept a long URL as input
- Generate a unique short code
- Store the mapping between short code and long URL
- Return the short code to the client

### FR2: Redirect Endpoint
- Accept a short code as input
- Lookup the corresponding long URL
- Redirect the client to the long URL
- Track the redirect event for statistics

### FR3: Stats Endpoint
- Accept a short code as input
- Return usage statistics for that short code

## Non-Functional Requirements

### NFR1: Technology Stack
- Java 17
- Spring Boot 3.x
- Gradle build system
- H2 in-memory database

### NFR2: API Format
- RESTful HTTP endpoints
- JSON request/response bodies (where applicable)

## Open Questions

### Domain Model
1. What statistics should be tracked? (click count only, or timestamps, user agents, IP addresses, referrers?)
2. Should short codes be randomly generated or sequential?
3. What character set for short codes? (alphanumeric, case-sensitive?)
4. What length for short codes?
5. Should there be collision handling or guaranteed uniqueness?

### API Design
6. What HTTP methods for each endpoint? (POST for shorten, GET for redirect and stats?)
7. What are the exact request/response formats?
8. What status codes for various scenarios? (404 for missing code, 400 for invalid URL?)
9. Should redirect be 301 (permanent) or 302 (temporary)?
10. URL validation rules? (require http/https scheme? allow localhost?)

### Data Persistence
11. Should URLs expire after a time period?
12. Should duplicate long URLs get the same short code or different codes?
13. Maximum URL length to accept?

### Error Handling
14. How to handle invalid URLs?
15. How to handle non-existent short codes?
16. Rate limiting requirements?

### Edge Cases
17. What if the same URL is shortened multiple times?
18. Should stats be publicly accessible or require authentication?
19. Can short codes be custom or only auto-generated?
20. Should there be a delete/disable endpoint for short codes?