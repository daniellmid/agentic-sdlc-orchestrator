# Release Checklist

## Pre-Deployment Verification

### Code Quality
- [ ] All unit tests passing (`./gradlew test`)
- [ ] Integration tests executed successfully
- [ ] Code coverage meets threshold (verify with Jacoco report)
- [ ] No critical SonarQube/linting violations
- [ ] Dependencies scanned for known vulnerabilities (OWASP Dependency-Check)

### Configuration Review
- [ ] H2 database path configured correctly (`./data/urlshortener.mv.db`)
- [ ] H2 AUTO_SERVER mode enabled for concurrent access
- [ ] Application properties reviewed for production settings
- [ ] Logging levels appropriate (INFO/WARN for production)
- [ ] CORS configuration reviewed if API accessed from browser

### Data Validation
- [ ] URL validation regex tested with edge cases
- [ ] 2048-character URL length limit verified
- [ ] Protocol enforcement (http/https) tested
- [ ] Short code uniqueness constraint verified in schema

### API Contract
- [ ] All endpoints return correct HTTP status codes:
  - [ ] POST `/api/shorten` returns 201
  - [ ] GET `/{shortCode}` returns 302
  - [ ] GET `/api/stats/{shortCode}` returns 200
  - [ ] Invalid requests return 400
  - [ ] Not found cases return 404
- [ ] JSON response schemas validated
- [ ] Error response format consistent

### Functional Testing
- [ ] Short code generation produces 6-character alphanumeric codes
- [ ] Collision detection and retry logic validated
- [ ] Redirect captures User-Agent and Referer headers
- [ ] Statistics accurately reflect redirect events
- [ ] Timestamp fields populated correctly (createdAt, lastAccessedAt)

### Performance & Scale
- [ ] Short code generation tested under concurrent load
- [ ] Database connection pooling configured
- [ ] Query performance acceptable (index on shortCode verified)
- [ ] Memory usage profiled under load
- [ ] No resource leaks detected

### Security
- [ ] URL validation prevents injection attacks
- [ ] No sensitive data logged
- [ ] H2 console disabled in production profile
- [ ] Exception messages don't expose internal details
- [ ] HTTPS enforced for production deployment (infrastructure)

## Deployment

### Build Artifact
- [ ] JAR built with production profile: `./gradlew bootJar`
- [ ] Artifact size reasonable (~50MB for Spring Boot app)
- [ ] JAR manifest contains correct version information

### Environment Setup
- [ ] Java 17 runtime available on target environment
- [ ] File system permissions allow database file creation
- [ ] Port 8080 available (or configured alternative)
- [ ] Adequate disk space for database growth

### Deployment Execution
- [ ] Backup existing database file (if applicable)
- [ ] Deploy JAR to target environment
- [ ] Start application: `java -jar urlshortener.jar`
- [ ] Verify application startup in logs
- [ ] Health check endpoint responding (if implemented)

### Post-Deployment Validation
- [ ] Smoke test: Create short URL via POST `/api/shorten`
- [ ] Smoke test: Redirect via GET `/{shortCode}` works
- [ ] Smoke test: Retrieve statistics via GET `/api/stats/{shortCode}`
- [ ] Database file created/updated in expected location
- [ ] No errors in application logs
- [ ] Response times acceptable (<200ms for redirect)

## Post-Release Monitoring

### Immediate (First 24 Hours)
- [ ] Monitor error rates in logs
- [ ] Verify database file size growth is reasonable
- [ ] Check for any 500 errors or exceptions
- [ ] Confirm redirect latency meets expectations
- [ ] Validate short code uniqueness maintained

### Ongoing
- [ ] Establish baseline metrics (requests/sec, latency percentiles)
- [ ] Monitor database disk usage
- [ ] Review logs for validation failures (potential attack patterns)
- [ ] Track short code generation collision rate
- [ ] Plan for database migration if H2 limitations encountered

## Rollback Plan

- [ ] Previous JAR version retained
- [ ] Database backup available
- [ ] Rollback procedure documented:
  1. Stop current application
  2. Restore previous JAR
  3. Restore database backup (if schema changed)
  4. Restart application
  5. Verify rollback successful

## Known Limitations (Document in Release Notes)

- H2 database not recommended for high-concurrency production use
- No short code expiration/TTL mechanism
- No rate limiting implemented
- No authentication/authorization
- No URL blacklist/malware checking
- Redirect tracking stores unbounded events (no retention policy)
