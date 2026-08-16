# Release Checklist

## Pre-Deployment Configuration
- [ ] Set `app.shortener.baseUrl` to production domain in `application.properties`
- [ ] Configure H2 file path for persistent storage (default: `./data/urlshortener`)
- [ ] Review thread pool sizing for `clickTrackingExecutor` (default: 2 core, 5 max threads)
- [ ] Set Spring profile to `prod` if environment-specific config exists
- [ ] Verify database file directory has write permissions

## Infrastructure Validation
- [ ] Confirm reverse proxy (nginx/ALB) forwards `X-Forwarded-For` header
- [ ] Verify proxy timeout ≥30s for slow upstream resolution
- [ ] Ensure redirect endpoint path `/{code}` routes to application (not static assets)
- [ ] Test 302 redirect behavior preserves query parameters
- [ ] Validate HTTPS termination at proxy layer (app serves HTTP internally)

## Database Readiness
- [ ] Create database file directory with sufficient disk space (estimate: 1KB/URL + 200B/click)
- [ ] Test H2 file lock behavior on restart (exclusive lock required)
- [ ] Verify indexes exist: `ShortenedUrl.shortCode` unique, `ClickEvent(shortCode, clickedAt)` composite
- [ ] Confirm transaction isolation level supports concurrent writes

## Functional Testing
- [ ] Shorten URL and verify response format matches `${baseUrl}/{code}`
- [ ] Access shortened URL, confirm 302 redirect to original destination
- [ ] Submit identical long URL twice, verify deduplication returns same code
- [ ] Trigger code collision (mock scenario), confirm retry succeeds within 3 attempts
- [ ] Request stats for valid code, verify count matches actual clicks
- [ ] Request stats for nonexistent code, confirm 4xx error response

## Performance & Load Testing
- [ ] Measure P95 latency for `/api/shorten` under 100 req/sec load
- [ ] Confirm redirect endpoint latency <50ms (excluding upstream DNS)
- [ ] Verify async click recording doesn't delay redirect response
- [ ] Test behavior when click event table exceeds 1M rows
- [ ] Monitor thread pool saturation under burst traffic (500+ simultaneous clicks)

## Monitoring & Observability
- [ ] Configure logging level (INFO for production, DEBUG for initial rollout)
- [ ] Verify exception stack traces logged for `ApplicationException` (code collisions, missing URLs)
- [ ] Set up alerts for:
  - Code collision retry exhaustion (3 consecutive failures)
  - Database file lock contention
  - Async executor queue overflow
  - Disk space <10% for H2 data directory
- [ ] Expose metrics endpoint (`/actuator/metrics`) if Spring Boot Actuator enabled

## Security Review
- [ ] Validate input sanitization prevents SQL injection (Spring Data JPA parameterization)
- [ ] Confirm no open redirect vulnerability (redirect target from database only)
- [ ] Test extremely long URLs (>2048 chars) for storage/query limits
- [ ] Review User-Agent string length limits to prevent DoS via oversized headers
- [ ] Verify IP address logging complies with data privacy requirements (GDPR/CCPA)

## Rollback Plan
- [ ] Document H2 file backup procedure (copy `urlshortener.mv.db` while app stopped)
- [ ] Test restoration from backup file
- [ ] Identify `baseUrl` config rollback steps if domain change needed
- [ ] Prepare previous JAR version for rapid redeployment

## Post-Deployment Verification
- [ ] Smoke test: create short URL, access it, verify redirect
- [ ] Check logs for startup errors or warnings
- [ ] Confirm click events appearing in database within 5 seconds of redirect
- [ ] Validate stats API returns expected counts for test URLs
- [ ] Monitor first 100 production requests for error rate <1%

## Documentation Updates
- [ ] Update runbook with production `baseUrl` and H2 file path
- [ ] Record expected request volumes and scaling constraints in ops docs
- [ ] Document known limitation: horizontal scaling requires database migration