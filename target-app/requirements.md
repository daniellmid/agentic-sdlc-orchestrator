# URL Shortener Requirements Specification

## Functional Requirements

### FR1: Shorten Endpoint
- **Description**: Accept a long URL and return a shortened identifier
- **Input**: Long URL (format unspecified)
- **Output**: Short code or full short URL (format unspecified)
- **Ambiguities**:
  - URL validation rules not specified (protocols, domains, length limits)
  - Short code generation algorithm not specified (random, sequential, hash-based)
  - Short code length and character set not specified
  - Collision handling strategy not specified
  - Custom short codes support not specified
  - Expiration policy not specified
  - Rate limiting not specified

### FR2: Redirect Endpoint
- **Description**: Accept a short code and redirect to the original URL
- **Input**: Short code (delivery mechanism unspecified - path param, query param)
- **Output**: HTTP redirect (status code unspecified - 301, 302, 307, 308)
- **Ambiguities**:
  - Behavior for non-existent short codes not specified
  - Behavior for expired URLs not specified
  - Whether to track the redirect event for stats

### FR3: Stats Endpoint
- **Description**: Provide statistics (metrics unspecified)
- **Ambiguities**:
  - Which statistics to track: click count, unique visitors, timestamps, referrers, geographic data, user agents?
  - Stats scope: per short URL, aggregate, time-windowed?
  - Authentication/authorization for viewing stats not specified
  - Real-time vs eventual consistency not specified

## Non-Functional Requirements

### NFR1: Technology Stack
- Java 17
- Spring Boot 3.x
- Gradle build tool
- H2 database (in-memory vs file-based not specified)

### NFR2: Unspecified Non-Functionals
- Performance targets (requests/sec, latency) not specified
- Scalability requirements not specified
- Data persistence requirements (ephemeral vs durable) not specified
- Security requirements (input sanitization, SQL injection prevention, XSS) not specified
- Monitoring and logging requirements not specified
- API documentation requirements not specified
- Error handling and response format standards not specified

## Open Questions
1. Should short codes be case-sensitive?
2. Should the system prevent duplicate long URLs or create new short codes each time?
3. What HTTP methods should each endpoint accept (GET, POST)?
4. What response format (JSON, plain text, HTML)?
5. Should there be an admin interface or API for managing/deleting short URLs?
6. What is the expected data volume and retention period?
7. Should the system support URL preview before redirect?
8. Are there any restricted domains or URL patterns to block?
9. Should stats be publicly accessible or require authentication?
10. Should the system track PII (IP addresses) for analytics?