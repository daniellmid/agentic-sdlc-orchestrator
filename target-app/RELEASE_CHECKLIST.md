# Release Checklist - URL Shortener v0.1.0

## Pre-Release Verification

### Code Quality
- [ ] All unit tests pass (`./gradlew test`)
- [ ] No compiler warnings in `./gradlew build`
- [ ] SonarQube/static analysis run (if tooling available)

### Critical Bug Resolution
- [ ] **BLOCKER:** Cache consistency bug documented in risk register
  - [ ] Decision: Ship with known limitation OR fix before release
  - [ ] If shipping: Customer communication drafted explaining access count staleness
  - [ ] If fixing: Refactor `incrementAccessCount` outside `@Cacheable` boundary

### Configuration Review
- [ ] `application.yml` reviewed for environment-specific overrides
- [ ] Caffeine cache spec validated: `maximumSize=10000,expireAfterWrite=3600s`
- [ ] HikariCP pool size appropriate for deployment size (current: 10)
- [ ] H2 database acknowledged as non-production (in-memory only)

### Database Schema
- [ ] Flyway/Liquibase migration scripts present (if applicable)
- [ ] Unique index on `url_mapping.short_code` verified in schema DDL
- [ ] H2 console disabled in production profile (`spring.h2.console.enabled=false`)

### Performance Validation (HIGH RISK - No Baselines)
- [ ] **WARNING:** No load test results available
  - [ ] Decision: Proceed with monitoring plan OR conduct pre-release load test
- [ ] Cache hit ratio target defined (recommendation: >70% for read-heavy workload)
- [ ] p95 latency target defined for GET /{shortCode} (recommendation: <50ms)

### Deployment Constraints
- [ ] **CRITICAL:** Single-instance deployment confirmed (Caffeine in-process cache)
- [ ] Horizontal scaling blocked until distributed cache implemented
- [ ] Restart procedure documented (data loss expected with H2)

### Security
- [ ] Input validation on `originalUrl` confirmed (null/empty check present)
- [ ] No sensitive data logged in exception messages
- [ ] SQL injection risk mitigated (Spring Data JPA parameterized queries)

### Monitoring & Observability
- [ ] Application logs configured (SLF4J/Logback)
- [ ] Health check endpoint enabled (`/actuator/health`)
- [ ] Metrics endpoint enabled (`/actuator/metrics`)
- [ ] Alerting rules defined:
  - [ ] Cache eviction rate spike (suggests capacity breach)
  - [ ] Short code collision exceptions (suggests hash weakness)
  - [ ] Database connection pool exhaustion

### Documentation
- [ ] README.md reviewed for accuracy (deployment steps, limitations)
- [ ] API documentation available (Swagger/OpenAPI if implemented)
- [ ] Known limitations communicated to stakeholders:
  - [ ] Access count staleness (cache bug)
  - [ ] Single-instance constraint
  - [ ] H2 data non-persistence
  - [ ] Manual collision retry required

### Rollback Plan
- [ ] Previous version artifact retained
- [ ] Rollback procedure documented
- [ ] Database migration rollback tested (if schema changes present)

## Post-Release Monitoring (First 24 Hours)

- [ ] Monitor cache hit ratio via `/actuator/metrics/cache.gets?tag=result:hit`
- [ ] Track collision rate via exception logs (grep "Short code collision")
- [ ] Verify access count increment behavior on cached vs. uncached requests
- [ ] Confirm memory usage stable under load (heap <80% with cache at capacity)

## Release Decision Matrix

| Risk | Severity | Mitigation | Go/No-Go |
|------|----------|------------|----------|
| Cache consistency bug | HIGH | Document limitation + monitoring | CONDITIONAL |
| No load testing | HIGH | Post-deployment monitoring plan | CONDITIONAL |
| H2 non-persistence | MEDIUM | Stakeholder acceptance required | CONDITIONAL |
| Single-instance only | MEDIUM | Document scaling limitation | GO |
| Collision retry manual | LOW | Operational runbook | GO |

**Final Approval Required From:**
- [ ] Engineering Lead (technical risk acceptance)
- [ ] Product Owner (functional limitation acceptance)
- [ ] Operations Team (monitoring/runbook readiness)

---

**Release Recommendation:** CONDITIONAL GO pending resolution of cache consistency bug and load testing gap. If stakeholders accept documented risks, release is feasible for low-traffic pilot deployment with intensive monitoring.