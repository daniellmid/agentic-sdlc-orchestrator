# Release Readiness Checklist

## Pre-Deployment Validation

### Database Migration (CRITICAL)
- [ ] **Replace H2 with production database**  
  Risk: Data loss on restart (H2 in-memory)  
  Action: Configure PostgreSQL/MySQL with persistent volume

- [ ] **Verify UNIQUE constraint on `alias` column**  
  Derived from: requirements-decision-0, implementation-decision-3  
  Test: Attempt duplicate alias insertion, expect constraint violation

- [ ] **Confirm case-insensitive collation**  
  Derived from: architecture-decision-0  
  Test: Insert 'TestAlias', query 'testalias' → should match  
  PostgreSQL: Use `CITEXT` type or `LOWER(alias)` index  
  MySQL: Use `utf8mb4_unicode_ci` collation

- [ ] **Add index on `expires_at` column**  
  Derived from: requirements-decision-4  
  Query: `CREATE INDEX idx_expires_at ON shortened_url(expires_at);`

### Configuration Review

- [ ] **Set production database connection pool**  
  Min size: 5, Max size: 20 (baseline; tune under load)  
  Timeout: 30s connection, 5s statement

- [ ] **Configure transaction timeout**  
  Default: 30s for `@Transactional` methods  
  Risk: Unbounded retries in `generateRandomAlias()` lock DB connections

- [ ] **Disable H2 console in production**  
  Property: `spring.h2.console.enabled=false`

- [ ] **Enable HTTPS for OpenAPI spec**  
  Derived from: architecture-decision-0  
  Update: `servers[].url` in OpenAPI YAML to production domain

### Risk Mitigation

- [ ] **Load test alias generation under concurrency**  
  Scenario: 100 concurrent requests creating random aliases  
  Success criteria: <1% HTTP 500 errors, <500ms p99 latency  
  Known gap: No distributed lock (see README limitations #2)

- [ ] **Verify expiration timestamp handling across timezones**  
  Derived from: implementation-decision-1  
  Test: Create link with `expiresAt=2025-06-01T00:00:00Z`, redirect at `2025-06-01T00:00:01Z` → expect HTTP 410  
  Risk: Clock skew between app servers (limitation #7)

- [ ] **Test mixed-case alias redirect**  
  Derived from: architecture-decision-0  
  Scenario: Create `/abc`, access `/ABC`, `/aBc` → all resolve to same URL

- [ ] **Simulate UUID collision storm**  
  Test: Mock `UUID.randomUUID()` to return repeating 8-char prefixes  
  Expected: HTTP 500 after 10 attempts (implementation-decision-3)  
  Mitigation: Monitor collision rate metric (not yet implemented)

### Security & Compliance

- [ ] **Validate SSRF protection in original URL**  
  Risk: Users input `http://169.254.169.254/...` (AWS metadata)  
  Gap: No URL validation implemented (out of scope for this iteration)  
  Recommendation: Add allowlist/denylist for redirect targets

- [ ] **Rate limit alias creation endpoint**  
  Risk: Alias space exhaustion attack (limitation #6)  
  Baseline: 10 requests/minute per IP

- [ ] **Log sensitive data handling**  
  Confirm: `original_url` not logged in plain text  
  Compliance: GDPR Article 32 (if storing user-identifiable URLs)

### Monitoring & Observability

- [ ] **Enable metrics for:**  
  - Alias generation attempts (counter: `alias.generation.attempts`)  
  - Collision retries (histogram: `alias.generation.collisions`)  
  - Expiration check outcomes (counter: `redirect.expired` vs. `redirect.success`)  
  - Redirect latency (histogram: `redirect.duration`)

- [ ] **Configure alerting thresholds:**  
  - Alias generation failure rate >0.1% → page  
  - p99 redirect latency >200ms → warn  
  - DB connection pool exhaustion → page

- [ ] **Structured logging validation**  
  Derived from: implementation-decision-2  
  Confirm: HTTP 410 responses log `expiredAt` timestamp  

### Regression Testing

- [ ] **Run full integration test suite**  
  Coverage gaps (from README): No concurrency or clock skew tests  

- [ ] **Backward compatibility check**  
  Derived from: requirements-decision-2  
  Verify: Existing shortened URLs (pre-expiration feature) still resolve  
  Test: Query rows where `expires_at IS NULL` → should redirect successfully

### Documentation

- [ ] **Update API documentation with production URL**  
- [ ] **Document expiration cleanup policy**  
  Open question: When/how to purge expired links (requirements-decision-1 deferred)

- [ ] **Publish risk register** (see RISK_REGISTER.md if created)

## Go/No-Go Criteria

**BLOCKING (must resolve before release):**
1. H2 database replaced with persistent store
2. Case-insensitive uniqueness verified on production DB
3. HTTPS enabled for API endpoints

**HIGH (resolve within 1 sprint post-release):**
4. Rate limiting implemented
5. Expiration cleanup job scheduled
6. Collision rate monitoring added

**MEDIUM (technical debt):**
7. Distributed alias generation lock
8. SSRF protection in URL validation
9. Clock skew mitigation (NTP sync verification)

---

**Sign-off Required:**
- [ ] Engineering Lead (database migration verified)
- [ ] SRE (monitoring/alerting configured)
- [ ] Security (rate limiting + SSRF assessment)
