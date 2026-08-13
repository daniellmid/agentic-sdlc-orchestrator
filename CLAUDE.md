# CLAUDE.md — Generation Guidance

Read this before writing any code in this repository.

**Java 17. Gradle (Groovy DSL). Two subprojects with different rules.**

This file is *advisory* — it shapes what you generate. The orchestrator's
`policies.yaml` is *mandatory* — it blocks at the exit gate. Where the two
overlap, the policy wins.

---

## Repository shape

```
orchestrator/   plain Java 17 CLI. NO Spring. NO JPA. NO web server.
target-app/     Spring Boot 3.x REST API. The URL shortener.
```

Conventions below are marked with the subproject they apply to. **Do not apply
Spring conventions to `orchestrator/`.** It has no controllers, no entities, no
`@Transactional`, and no application context.

---

## Java 17 constraints

- Records: yes. Use them for all value types.
- Sealed interfaces: yes.
- Text blocks: yes.
- **Virtual threads: NO** — Java 21 only. Use `Executors.newFixedThreadPool(n)`.
- **Pattern matching for switch: NO** — preview in 17. Use regular switch.

---

## BOTH subprojects

- Constructor injection / constructor-set final fields. Never field injection.
- No wildcard imports.
- `final` on fields that are not reassigned.
- Records for DTOs and value objects. Classes only when behavior or mutability
  is genuinely required.
- Never log passwords, tokens, authorization headers, API keys, or PII.
- Never hardcode credentials. Read from environment variables.
- Javadoc on public types and non-obvious methods only. No comment noise.

### Testing (both)

- JUnit 5. Mockito for unit tests.
- Naming: `methodName_stateUnderTest_expectedBehavior`
  - `shorten_whenUrlIsMalformed_throwsApplicationException`
  - `fold_whenJournalHasApprovalGranted_resumesFromBlockedNode`
- Unit tests: `@ExtendWith(MockitoExtension.class)`, `@Mock` dependencies,
  `@InjectMocks` the subject.
- Every class with real logic gets a unit test. No exceptions in `orchestrator/`
  — the engine is the graded artifact and must be demonstrably tested.

---

## `orchestrator/` only

Plain Java. Dependencies: Jackson (JSON), SnakeYAML (policy/scenario config),
JUnit, Mockito, java.net.http (LLM calls). **Nothing else. No Spring.**

- Package root: `com.assessment.orchestrator`
- Subpackages: `graph`, `engine`, `journal`, `gate`, `policy`, `agent`, `llm`,
  `metrics`, `cli`
- Immutability by default. `WorkflowRun` state is *derived* by folding the event
  journal — never mutate and persist a state object.
- The journal is append-only. Nothing rewrites `run.jsonl`. Ever.
- All timestamps `Instant`, serialized ISO-8601 UTC.
- Errors: throw `OrchestrationException` (extends `RuntimeException`). The CLI
  catches at the top level, emits a `RUN_FAILED` audit event, exits non-zero.
- No `System.out.println` outside `cli/`. Everything else returns values or
  emits audit events.

---

## `target-app/` only

Spring Boot 3.x REST API. Package root: `com.assessment.urlshortener`.

### Package structure

| Package | Purpose |
| --- | --- |
| `controller/` | REST endpoints only. No business logic. |
| `service/` | Business logic. One service per domain concept. |
| `repository/` | Spring Data interfaces. |
| `entity/` | Persistence classes. |
| `model/` | Request/response DTOs. Never expose entities. |
| `exception/` | `ApplicationException` + global handler. |
| `config/` | `@Configuration` classes. |
| `constants/` | `ServiceConstants`, non-instantiable. |

### Controllers

- `@RestController`, `@RequestMapping("/api")`, `@Validated`, `@Slf4j`
- **No `@CrossOrigin`.** There is no frontend. If CORS is ever needed, configure
  it centrally via a `CorsConfigurationSource` bean — never per-controller.
- Return `ResponseEntity<T>` from every endpoint.
- Never throw manually. Delegate to the service; let the global handler map it.
- Constructor injection.
- SpringDoc: `@Tag`, `@Operation`, `@ApiResponses` on each method.

### Services

- `@Service`, constructor injection.
- **Never reference `ResponseEntity` or `HttpStatus`.** Throw
  `ApplicationException` instead. This is enforced by policy CONV-002.
- `@Transactional` on write methods only. Never on controllers or repositories.

### Exception handling

- **One** global `@RestControllerAdvice`. Not per-controller groups.
- `ApplicationException extends RuntimeException implements Serializable`
  - fields: `httpCode` (int), `httpStatus` (String), `httpMessage` (String),
    `details` (Object)
- All handlers return `ResponseEntity<Error>`.
- `Error` model fields: `code` (int), `status` (String), `message` (String),
  `details` (Object), `traceId` (String).
- **Log levels:** WARN for handled/business exceptions and 4xx. **ERROR for the
  catch-all `Exception` handler** — unexpected 5xx must be visible to alerting.
- **The catch-all must not leak internals.** Never put stack traces, SQL text, or
  exception messages into `details` on a 500. Log them; return `traceId` only.

### Validation

- `@Valid` on `@RequestBody`. `@Validated` at class level.
- The inbound URL is untrusted user input. Validate it properly:
  `@NotBlank`, `@Pattern` for scheme allowlist (http/https only), `@Size` max.
  Reject `javascript:`, `data:`, and `file:` schemes explicitly.
- `MethodArgumentNotValidException` returns field-level detail:
  `{ field, issue ("missing" | "invalid"), rejectedValue, message }`

### Constants

- `ServiceConstants`, private constructor, static final only.
- All user-facing message strings as constants. Never inline.

### Persistence — domain note

The short code is a Base62 string and is the **natural primary key**. Do not
introduce a surrogate UUID id. The house convention mandating
`GenerationType.UUID` does not apply here; the natural key is the product.

Use H2 in-memory for the prototype. Keep the repository interface clean so the
engine could be swapped.

### Endpoints

```
POST /api/shorten          {url}          -> 201 {code, shortUrl}
GET  /{code}                              -> 302 redirect
GET  /api/{code}/stats                    -> 200 {code, url, clicks, createdAt}
```

---

## Explicitly OUT of scope

Do not add, do not suggest, do not pull in transitively:

JWT / OAuth2 · Azure Key Vault · Spring Cloud Config · `bootstrap.yml` ·
Excel/Apache POI · Spring Mail · Thymeleaf · WebClient/WebFlux · MapStruct ·
Flyway/Liquibase · JPA auditing · Logstash encoders · Redis · Docker Compose

If you believe one is genuinely required, **stop and ask.** Do not add it.

---

## Working agreement

Build one section at a time. After each: compile, run tests, stop. Do not run
ahead into the next component. Scope creep in generated code is the failure mode
this repository exists to demonstrate a solution to.
