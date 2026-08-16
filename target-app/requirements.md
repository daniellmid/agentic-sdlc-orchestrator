# URL Shortener Requirements

## Overview
Build a URL shortener service with three core endpoints: shorten, redirect, and stats.

## Functional Requirements

### 1. Shorten Endpoint
- Accept a long URL as input
- Generate a short code/identifier
- Store mapping between short code and original URL
- Return the shortened URL to caller

### 2. Redirect Endpoint
- Accept a short code as input
- Lookup original URL from short code
- Redirect user to original URL
- Handle non-existent short codes

### 3. Stats Endpoint
- Provide statistics about shortened URLs
- Return information about URL usage

## Technical Constraints
- Java 17
- Spring Boot 3.x
- Gradle build system
- H2 database for persistence

## Open Questions & Ambiguities

### Shorten Endpoint Ambiguities
1. **Input format**: REST POST with JSON body? Query parameter? Path variable?
2. **Short code generation**: Random? Sequential? Custom aliases allowed?
3. **Short code length**: How many characters?
4. **Collision handling**: What if generated code already exists?
5. **URL validation**: Should we validate URL format before accepting?
6. **Duplicate URLs**: Create new short code or return existing one?
7. **Response format**: JSON object with full shortened URL? Just the code?
8. **Base URL**: Where is the shortener hosted? (e.g., http://short.ly/)

### Redirect Endpoint Ambiguities
9. **HTTP method**: GET with short code in path?
10. **Redirect type**: 301 (permanent) or 302 (temporary)?
11. **Not found behavior**: 404 error? Custom error page? JSON error?
12. **Tracking**: Should redirect increment access count?

### Stats Endpoint Ambiguities
13. **Scope**: Stats for single short code? All URLs? System-wide?
14. **Metrics**: What statistics? (access count, creation date, last accessed, etc.)
15. **Input format**: Query by short code? ID? Original URL?
16. **Authorization**: Public access or restricted?
17. **Response format**: JSON structure?

### Data & Persistence Ambiguities
18. **TTL/Expiration**: Do shortened URLs expire? If so, when?
19. **Storage schema**: Single table? Multiple tables? What fields?
20. **Case sensitivity**: Are short codes case-sensitive?
21. **Character set**: Alphanumeric only? Special characters allowed?

### Non-Functional Ambiguities
22. **Concurrency**: How to handle simultaneous shortening requests?
23. **Rate limiting**: Should we limit requests per user/IP?
24. **Authentication**: Required for any endpoints?
25. **CORS**: Cross-origin requests allowed?
26. **Logging**: What level of audit trail needed?
27. **Error handling**: Standard error response format?

## Assumptions Made
- Service will be HTTP-based REST API
- In-memory H2 database is acceptable (no persistence across restarts)
- No authentication/authorization required
- Single-node deployment (no distributed system concerns)
- English ASCII character set for short codes