# Release Checklist

## Pre-Release Verification

### Code Quality
- [ ] All unit tests pass (`./gradlew test`)
- [ ] Integration tests verify end-to-end flows (shorten → redirect → stats)
- [ ] Code coverage ≥80% for service and repository layers
- [ ] No compiler warnings or deprecation notices
- [ ] Static analysis clean (SpotBugs, PMD, Checkstyle)

### Functional Requirements (from requirements-decision-*)
- [ ] POST /api/shorten creates 6-char alphanumeric codes (requirements-decision-3)
- [ ] Same long URL generates NEW codes each time (requirements-decision-2)
- [ ] GET /{shortCode} returns 302 redirect (requirements-decision-1)
- [ ] GET /api/stats returns clickCount and createdAt (requirements-decision-0)
- [ ] Click tracking atomically increments on redirect (architecture-decision-2)
- [ ] Short code collision retry works (max 5 attempts) (requirements-decision-4)

### API Contract
- [ ] OpenAPI/Swagger spec matches implementation
- [ ] HTTP status codes match architecture-decision-5:
  - POST /api/shorten: 201 Created, 400 Bad Request
  - GET /{shortCode}: 302 Found, 404 Not Found
  - GET /api/stats/{shortCode}: 200 OK, 404 Not Found
- [ ] URL validation enforces http/https and 2048 char limit (architecture-decision-3)

### Database
- [ ] H2 schema auto-created with correct constraints (implementation-decision-0)
- [ ] Unique index on short_code exists and enforced
- [ ] Click increment query tested under concurrent load (implementation-decision-1)
- [ ] UrlMapping entity immutability verified (implementation-decision-2)

### Configuration
- [ ] application.properties/yml configured for target environment
- [ ] H2 console disabled in production profile
- [ ] Logging level appropriate (INFO for prod, DEBUG for dev)
- [ ] Server port configured (default 8080)

## Known Limitations to Document

### Critical (Must Communicate)
- [ ] **Data Loss on Restart**: H2 in-memory DB loses all data when service stops
- [ ] **No Authentication**: All endpoints publicly accessible without auth
- [ ] **No Rate Limiting**: Service vulnerable to spam/abuse
- [ ] **Single Instance Only**: No coordination for distributed deployment

### Important (Should Communicate)
- [ ] **No Expiration**: Short codes never expire or get recycled
- [ ] **No Custom Codes**: Users cannot choose their own short codes
- [ ] **No Deletion API**: Cannot remove or update existing mappings
- [ ] **No URL Sanitization**: Does not filter malicious/phishing URLs
- [ ] **Case Sensitivity**: Short codes are case-sensitive (abc123 ≠ ABC123)

### Minor (Nice to Document)
- [ ] **No Analytics**: Only basic click count tracked
- [ ] **No URL Normalization**: Trailing slashes treated as different URLs
- [ ] **Collision Failure**: 5-retry limit may fail under extreme load (1 in 10^9 probability)

## Deployment

### Build Artifacts
- [ ] JAR built successfully (`./gradlew bootJar`)
- [ ] JAR size reasonable (<50MB)
- [ ] Manifest includes correct main class

### Runtime Environment
- [ ] Java 17 runtime available on target system
- [ ] Sufficient memory allocated (recommend ≥512MB heap)
- [ ] Port 8080 available or server.port configured

### Smoke Tests (Post-Deployment)
- [ ] Service starts without errors
- [ ] Health endpoint responds (if implemented)
- [ ] POST /api/shorten creates short URL
- [ ] GET /{shortCode} redirects correctly
- [ ] GET /api/stats returns valid data
- [ ] Click count increments on each redirect

## Rollback Plan
- [ ] Previous JAR version available
- [ ] Rollback procedure documented
- [ ] Data migration plan (N/A for H2 in-memory)

## Post-Release Monitoring
- [ ] Application logs monitored for errors
- [ ] Response time metrics tracked
- [ ] 4xx/5xx error rates monitored
- [ ] Database connection pool health checked

## Sign-Off
- [ ] Tech Lead approval
- [ ] QA sign-off on test results
- [ ] Product Owner acceptance of limitations
- [ ] Operations team notified of deployment