# URL Shortener - Normalized Requirements Specification

## Identified Requirements

### Functional Requirements

1. **Shorten Endpoint**: System must provide an endpoint to create shortened URLs
2. **Redirect Endpoint**: System must provide an endpoint to resolve short codes and redirect users
3. **Stats Endpoint**: System must provide an endpoint to retrieve statistics

### Non-Functional Requirements
*(None explicitly stated)*

## Critical Ambiguities & Open Questions

### Architecture & Deployment
- What is the target deployment environment? (local, cloud, containerized, serverless)
- What programming language/framework should be used?
- What database technology is required? (SQL, NoSQL, in-memory, file-based)
- Is this a monolith, microservices, or serverless functions architecture?
- What are the scalability requirements?
- What are the availability requirements (SLA)?

### Shorten Endpoint
- What HTTP method? (POST assumed, but not specified)
- What is the request format? (JSON body, form data, query params)
- What input parameters are required? (original URL only, or custom slug, expiration, etc.)
- What is the response format?
- Should custom short codes be allowed, or only auto-generated?
- What short code generation algorithm? (random, hash-based, sequential)
- What character set for short codes? (alphanumeric, case-sensitive)
- What is the short code length? (fixed or variable)
- Should duplicate URLs create new short codes or return existing?
- What URL validation is required?
- Are there URL length limits?
- Are there domain restrictions (allowlist/blocklist)?
- What happens if short code collision occurs?
- Should there be rate limiting?
- Does this require authentication/authorization?

### Redirect Endpoint
- What HTTP method? (GET assumed, but not specified)
- What is the URL pattern? (/{shortCode}, /r/{shortCode}, etc.)
- What HTTP status code for redirect? (301, 302, 307, 308)
- What happens if short code doesn't exist? (404, custom page)
- What happens if URL has expired?
- Should redirect tracking be synchronous or asynchronous?
- Should there be bot detection/filtering?
- Are there geographic restrictions?

### Stats Endpoint
- What HTTP method? (GET assumed, but not specified)
- What statistics are tracked? (click count only, or timestamps, referrers, user agents, geolocation, etc.)
- What is the URL pattern? (/stats/{shortCode}, /api/stats/{shortCode}, etc.)
- What is the response format?
- Should stats be real-time or eventually consistent?
- Should stats be public or require authentication?
- Are there privacy considerations (GDPR, anonymization)?
- What aggregation levels? (total only, daily, hourly, per-referrer, etc.)
- What time range for historical stats?
- Should there be stats export functionality?

### Data Management
- Should shortened URLs expire? If so, default TTL?
- Is there a URL deletion/deactivation endpoint needed?
- Should there be an admin interface?
- What data retention policies apply?
- Should there be audit logging?

### Security
- Authentication mechanism? (API keys, OAuth, none)
- Authorization model? (public, per-user, multi-tenant)
- Rate limiting strategy?
- Protection against malicious URLs (phishing, malware)?
- HTTPS enforcement?
- CORS policy?

### Performance
- Expected request volume?
- Expected latency requirements?
- Caching strategy?

### Observability
- Logging requirements?
- Monitoring/metrics requirements?
- Error reporting?

## Assumptions Made for Baseline Specification

*(No assumptions resolved - all ambiguities preserved for explicit decision-making)*

## Out of Scope

*(Cannot determine without clarification on core requirements)*

## Dependencies

*(Cannot determine without technology stack decisions)*