# URL Shortener Enhancement: Custom Aliases and Link Expiration

## Context
This specification extends an **existing** URL shortener application.

## Functional Requirements

### FR-1: Custom Aliases
- Users MAY provide a custom alias when creating a shortened URL
- If no alias is provided, the system MUST generate one automatically
- Custom aliases MUST be validated for:
  - Uniqueness (collision detection)
  - Allowed character set (undefined: alphanumeric only? symbols? case-sensitivity?)
  - Length constraints (undefined: min/max bounds?)

### FR-2: Link Expiration
- Shortened URLs MAY have an expiration timestamp
- Expired links MUST NOT redirect to the target URL
- Expiration behavior after expiry is undefined:
  - Return 404? 410 Gone? Custom error page?
  - Soft-delete vs. hard-delete from database?
  - Is re-creation of same alias allowed after expiration?

### FR-3: Existing System Integration
- MUST preserve existing URL shortening functionality
- MUST maintain compatibility with existing data schema (if any)
- Migration strategy for existing URLs is undefined

## Non-Functional Requirements

### NFR-1: Performance
- Expiration checks MUST NOT significantly degrade redirect latency
- Index strategy for expiration queries is undefined

### NFR-2: Data Persistence
- H2 database MUST store:
  - Original URL
  - Alias (custom or generated)
  - Expiration timestamp (nullable)
  - Creation metadata (timestamp, etc.)

## Open Questions
1. What is the existing schema? (affects migration)
2. What is the existing alias generation algorithm? (affects uniqueness)
3. Should expiration be:
   - Absolute timestamp?
   - TTL (time-to-live) duration?
   - Both options available?
4. Who can set expiration? (all users? admin only?)
5. Is there an API or just a web UI?
6. Should expired links be:
   - Automatically purged (background job)?
   - Kept indefinitely for analytics?
7. Custom alias conflict resolution:
   - Reject with error?
   - Suggest alternatives?
8. Case sensitivity: Is "MyLink" different from "mylink"?
9. Allowed characters: Unicode? Emoji? URL-safe only?
10. Maximum expiration duration limit?
11. Can expiration be updated/extended after creation?
12. Metrics/analytics requirements for expired vs. active links?