# ADR-001: Alias Validation Strategy

## Status
Accepted

## Context
Custom aliases must be validated for format, uniqueness, and case-insensitivity while maintaining backward compatibility with auto-generated aliases.

## Decision
Implement two-tier validation:
1. **Format Validation**: AliasValidator component enforces:
   - Lowercase normalization (convert input to lowercase)
   - Regex pattern `^[a-z0-9-]{1,50}$`
   - Reject if fails pattern after normalization
2. **Uniqueness Validation**: Repository-level enforcement via:
   - Database UNIQUE constraint on alias column
   - Case-insensitive query `findByAliasIgnoreCase(String)`
   - Service layer checks `existsByAliasIgnoreCase()` before insert

## Rationale
- **Lowercase normalization** eliminates case sensitivity issues (e.g., "MyLink" vs "mylink" are same alias)
- **Regex validation** prevents injection attacks and enforces consistent URL structure
- **DB constraint** provides ultimate uniqueness guarantee even under concurrent requests
- **Case-insensitive queries** handle legacy data where aliases might have mixed case
- **50-char limit** balances usability with database performance (indexed VARCHAR)

## Consequences
- All aliases stored in lowercase (displayed as-is to users)
- Validation failures return HTTP 400 with clear error messages
- Alias conflicts return HTTP 409 (distinct from format errors)
- Existing auto-generated aliases (6-char alphanumeric) remain valid under new rules

## Derived From
- requirements-decision-0: Alias validation rules
- impact-analysis-decision-0: AliasValidator component design
- impact-analysis-decision-3: Uniqueness enforcement mechanism