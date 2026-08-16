# URL Shortener Requirements

## Functional Requirements

### FR1: Shorten Endpoint
- Accept a long URL and return a shortened URL
- Generate unique short codes for each URL
- Store mapping between short code and original URL

### FR2: Redirect Endpoint
- Accept a short code
- Redirect user to the original long URL
- Return 404 if short code does not exist

### FR3: Stats Endpoint
- Provide statistics for shortened URLs
- Return data associated with a short code

## Non-Functional Requirements

### NFR1: Technology Stack
- Java 17
- Spring Boot 3.x
- Gradle build system
- H2 in-memory database

### NFR2: API Design
- RESTful HTTP endpoints
- JSON request/response format

## Open Questions

1. Should the shorten endpoint be idempotent (same URL returns same short code)?
2. What statistics should the stats endpoint return (click count, creation date, last accessed)?
3. Should there be authentication/authorization for creating or viewing stats?
4. What is the length and character set for generated short codes?
5. Should short codes expire after a certain time period?
6. Should there be rate limiting on any endpoints?
7. Should the system validate URLs before shortening (check format, reachability)?
8. What HTTP status codes should be returned for various scenarios?
9. Should redirect tracking be anonymous or capture user information?
10. Should there be a custom short code option or only auto-generated codes?
11. What happens if the same URL is shortened multiple times?
12. Should stats be real-time or eventually consistent?
13. Should there be pagination for stats if multiple URLs exist?
14. What is the expected scale (requests per second, total URLs)?
15. Should there be an admin interface or deletion capability?