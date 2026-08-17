# Risk Register - URL Shortener Service

## Critical Risks (Deployment Blockers)

### R1: Data Loss on Restart
**Severity**: Critical | **Probability**: Certain | **Impact**: Total data loss
- **Description**: H2 in-memory database loses all shortened URLs on application restart
- **Root Cause**: No persistent storage configured (architecture-decision-4 implies in-memory)
- **Mitigation**: Configure H2 file-based persistence or migrate to PostgreSQL/MySQL
- **Status**: OPEN - No persistent storage implementation exists

### R2: Short Code Collision Under Load
**Severity**: Critical | **Probability**: Medium | **Impact**: Service degradation/failure
- **Description**: 5-retry limit (MAX_COLLISION_RETRIES) may fail under concurrent load
- **Root Cause**: No distributed locking, probabilistic collision increases with dataset size
- **Derived From**: architecture-decision-0, implementation-decision-1
- **Mitigation**: Implement distributed lock, increase retries, or pre-generate codes
- **Status**: OPEN - Single-instance assumption not validated

### R3: Race Condition in Access Counting
**Severity**: High | **Probability**: High | **Impact**: Inaccurate metrics
- **Description**: Concurrent GET requests may lose access count increments
- **Root Cause**: Read-modify-write without optimistic locking
- **Derived From**: architecture-decision-1, implementation-decision-2
- **Mitigation**: Add @Version field or use database atomic increment
- **Status**: OPEN - No concurrency controls implemented

## High Risks

### R4: Hardcoded Base URL
**Severity**: High | **Probability**: Certain | **Impact**: Broken links in non-local environments
- **Description**: buildShortUrl() returns "http://localhost:8080/" hardcoded
- **Mitigation**: Externalize to application.properties with environment-specific values
- **Status**: OPEN - No configuration property exists

### R5: No Rate Limiting
**Severity**: High | **Probability**: Medium | **Impact**: Resource exhaustion, cost overrun
- **Description**: Unlimited POST /api/shorten requests enable abuse
- **Mitigation**: Implement IP-based rate limiting (Spring RateLimiter, Redis)
- **Status**: OPEN - No throttling mechanism

### R6: URL Validation Gaps
**Severity**: High | **Probability**: Low | **Impact**: Security/phishing vectors
- **Description**: Regex allows potentially malicious domains, no blocklist
- **Derived From**: implementation-decision-0
- **Mitigation**: Integrate URL reputation service or maintain blocklist
- **Status**: OPEN - No security filtering beyond format

## Medium Risks

### R7: No Expiration/Cleanup
**Severity**: Medium | **Probability**: High | **Impact**: Database bloat over time
- **Description**: URLs accumulate indefinitely, no TTL or archival
- **Mitigation**: Add expiresAt field and scheduled cleanup job
- **Status**: OPEN - No lifecycle management

### R8: No Custom Short Codes
**Severity**: Medium | **Probability**: Low | **Impact**: User experience limitation
- **Description**: Cannot specify vanity URLs or branded codes
- **Mitigation**: Add optional customCode field with validation
- **Status**: ACCEPTED - Out of scope for MVP

### R9: Duplicate URL Storage
**Severity**: Medium | **Probability**: High | **Impact**: Wasted storage
- **Description**: Same URL generates multiple short codes
- **Derived From**: architecture-decision-3, implementation-decision-5
- **Mitigation**: Add optional deduplication via originalUrl index
- **Status**: ACCEPTED - Design decision, not defect

### R10: HTTP-Only Service
**Severity**: Medium | **Probability**: Certain | **Impact**: Security/compliance
- **Description**: No HTTPS support, credentials/data in cleartext
- **Mitigation**: Configure TLS in production, reverse proxy, or load balancer
- **Status**: OPEN - No TLS configuration

## Low Risks

### R11: Limited URL Scheme Support
**Severity**: Low | **Probability**: Medium | **Impact**: Feature limitation
- **Description**: Rejects ftp://, mailto:, other valid schemes
- **Derived From**: implementation-decision-0
- **Mitigation**: Expand regex or use java.net.URI validation
- **Status**: ACCEPTED - http/https sufficient for MVP

### R12: H2 Console Exposure
**Severity**: Low | **Probability**: Medium | **Impact**: Information disclosure
- **Description**: If enabled, console accessible without authentication
- **Mitigation**: Disable in production, add authentication
- **Status**: OPEN - Configuration not reviewed

## Assumptions Requiring Validation

1. **Single-Instance Deployment**: No horizontal scaling planned (affects R2)
2. **Low Traffic Volume**: <100 req/sec (affects R3, R5)
3. **Short-Lived Environment**: Data loss acceptable (affects R1)
4. **Trusted Users**: No malicious actors (affects R5, R6)
5. **Development/Demo Use**: Not production-grade (affects R1, R4, R10)

## Risk Summary
- **Critical**: 3 open
- **High**: 4 open
- **Medium**: 3 open, 2 accepted
- **Low**: 1 open, 1 accepted

**Deployment Recommendation**: **DO NOT DEPLOY TO PRODUCTION** until R1-R3 resolved.