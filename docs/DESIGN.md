# Design

## Goals and scope

A service that lets recruiters keep candidate records and find the right people quickly. I treated it as the first version of something that will grow: the code is kept small, but the decisions that are expensive to change later (API contract, schema ownership, concurrency, error format, security model) are made properly now.

Out of scope on purpose: a UI, file uploads (CVs), and a full identity provider.

## Architecture

A layered modular monolith:

```
HTTP ──► CorrelationIdFilter ──► Spring Security ──► CandidateController ──► CandidateService ──► CandidateRepository ──► PostgreSQL
                                                     (validation, HTTP)      (rules, transactions)  (JPA + Specifications)
```

- **Controller:** HTTP concerns only (status codes, headers, ETags, binding and validation).
- **Service:** business rules (email uniqueness, version checks, soft delete, sort whitelist) and transaction boundaries. It returns API records rather than entities, so every lazy load happens inside the transaction. `open-in-view` is disabled so that this is enforced rather than hidden.
- **Repository:** Spring Data JPA. Search is built from small composable `Specification`s, so adding a filter is one method plus one line in the service.

A monolith is the right size for this problem. Splitting into services now would add network calls, deployment and consistency problems without any benefit at this scale. The package boundaries are where a split would happen later.

## Data model

```
candidates                                   candidate_skills
──────────────────────────────────           ─────────────────────────
id                 uuid  PK                  candidate_id  uuid FK ─┐
first_name, last_name                        skill         varchar  │ PK(candidate_id, skill)
email              unique among active rows                         │
phone, current_title, current_company        index on (skill)       │
city, country                                                       │
years_of_experience numeric(3,1)  ◄─────────────────────────────────┘
notice_period_days
status   (NEW … HIRED/REJECTED)
source   (REFERRAL, LINKEDIN, …)
version, created_at, updated_at, deleted_at
```

Decisions:

- **UUID keys.** They can't be guessed or enumerated through the API, and can be generated without a database round trip (useful later when sharding or importing).
- **Email is normalized (trimmed and lower-cased)** before it is stored, and a *partial* unique index (`where deleted_at is null`) enforces uniqueness among active candidates. The service checks first so it can return a friendly 409. The index is the real guarantee: if two requests race, the loser's constraint violation is also turned into a 409.
- **Skills as a value collection**, lower-cased, in their own table. Filtering ("must have Java *and* Spring") becomes indexed lookups instead of string matching. I chose a simple `(candidate_id, skill)` table over a separate `skills` master table: there is no skill metadata yet, and a master table would need find-or-create logic with its own race conditions. That table is the natural next step once there is a curated skills taxonomy (synonyms such as "JS"/"JavaScript", categories).
- **Status and source are enums** stored as strings: readable in the database, and safe to reorder.
- **Soft delete.** Recruitment data has audit value, and accidental deletes are costly. Hibernate's `@SQLRestriction` hides deleted rows from *every* query, so no code path can forget the filter. For GDPR "right to be forgotten" requests, a separate hard-delete or anonymization job would be needed (see *Next steps*).
- **Timestamps are set by the entity itself** (`@PrePersist`/`@PreUpdate`) from a single instant truncated to microseconds. Hibernate's `@CreationTimestamp`/`@UpdateTimestamp` read the clock separately, so a new record showed slightly different `createdAt` and `updatedAt` values.
- **Experience is `numeric(3,1)`**, not a float: values like 4.5 years compare exactly.
- **The schema is owned by Flyway** (`db/migration`). Hibernate runs with `ddl-auto=validate`, so it fails at startup if code and schema drift apart. It never changes the schema itself.

## API design

- Resource-oriented, versioned under `/api/v1`, documented with OpenAPI (Swagger UI).
- **Request and response records are separate from the entity**, so internal fields (`deletedAt`) never leak and the database can change without breaking clients.
- **PUT is a full replace protected by optimistic locking.** `GET` returns the version as an `ETag`. `PUT` must send it back in `If-Match`. A stale version returns **412**, and a missing header returns **428**. This prevents the classic lost update where two recruiters edit the same candidate and the second silently overwrites the first. The same rule is enforced at the database level by JPA's `@Version`, which catches a concurrent update between the check and the write.
- **PATCH for partial edits.** The most frequent change is moving a candidate through the pipeline, which shouldn't require resending (and possibly overwriting) the whole record. PATCH changes only the fields present and follows the same `If-Match`, validation and email rules as PUT. A missing or null field means "unchanged", so clearing an optional field is done with PUT. This is simpler than full JSON Merge Patch (RFC 7396), where null means "remove". Changing only the skills still increments the version, which an integration test checks.
- **Search is one endpoint with optional, AND-combined filters**, paginated by default. The page size is capped at 100, and sorting is restricted to a whitelist of indexed fields. Otherwise an arbitrary `sort=` could trigger an expensive unindexed sort, or a 500 from JPA. The id is always added as a final sort key so paging is deterministic.
- **Free text** splits the query into words, and every word must match one of name, email, title or company ("jane acme" finds Jane at Acme). User input is escaped so `%` and `_` are literal characters, not wildcards.
- **Paged responses** use a small `PageResponse` record rather than Spring's `Page`, so the JSON contract doesn't depend on framework internals.

## Error handling

All errors use RFC 9457 Problem Details (`application/problem+json`) from one `@RestControllerAdvice`:

- Validation errors list every bad field. Type conversion failures (e.g. `status=FOO`) get a clean "has an invalid value" message instead of framework text.
- Domain exceptions map to specific codes: 404, 409, 412, 428 and 400.
- Unexpected exceptions are logged in full on the server, with the correlation id. The client gets a generic message and that id, never a stack trace or internal detail.

## Security

- HTTP Basic, stateless, with two roles: `VIEWER` (read and search) and `RECRUITER` (also write). CSRF is disabled because there are no cookies or sessions. Health and API docs are public.
- Credentials come from configuration and environment variables. Passwords are hashed in memory with BCrypt (via the delegating encoder).
- SQL injection is prevented by JPA parameter binding. All input is length-limited by validation, which matches the column sizes.
- **Personal data is kept out of logs.** Access logs record method, path and status but not the query string (searches contain names and emails). Exception messages never include the email. The correlation id taken from the caller's header is validated against a strict pattern, so it can't be used to inject fake log lines.

For production, Basic auth would be replaced by OAuth2/OIDC (Spring Security resource server with JWTs from the company's identity provider), plus per-tenant authorization.

## Logging and observability

- Every request gets a correlation id (from `X-Correlation-Id`, or generated). It is returned in the response, stored in the logging MDC, and printed on every log line.
- One access log line per request, with duration.
- The `prod` profile switches to structured JSON logs (ECS format) for log aggregation.
- Spring Boot Actuator provides `/actuator/health` (used by container orchestration) and metrics.

## Performance

- Every filterable column has an index (partial indexes on active rows only). Free-text search uses PostgreSQL **trigram GIN indexes**, because `LIKE '%term%'` can't use a btree index.
- The "has all skills" filter uses one correlated `EXISTS` per skill instead of a join. A join would duplicate rows and break the page counts.
- **No N+1 queries:** a page of candidates loads all their skills in one extra query (`hibernate.default_batch_fetch_size`). I verified this by inspecting the generated SQL: a 4-row page runs one `select … where candidate_id = any(?)`.
- Everything is paginated. Nothing returns an unbounded list.

## Testing strategy

| Layer | Tool | Why |
|---|---|---|
| Service rules | JUnit + Mockito | Fast, precise checks of each business rule, including the race-condition path |
| Web layer | `@WebMvcTest` + Spring Security test | Validation messages, error format, status codes and role rules, without a database |
| Full stack | `@SpringBootTest` + **Testcontainers PostgreSQL** | Migrations, indexes, case-insensitivity, `EXISTS` subqueries and soft delete behave exactly as in production |

I deliberately avoided H2 for the database tests. The search relies on PostgreSQL behaviour (partial indexes, `pg_trgm`, `= any(?)`) that an in-memory substitute would either not support or would emulate differently, which gives false confidence. The search tests use one small, hand-written data set where every expected result can be checked by reading it, and a table-driven test covering each filter and their combinations.

## Scaling for many more users and records

The current design is stateless at the application tier and already avoids the common traps (offset scans on unindexed sorts, N+1 queries, unbounded results). Growth would be handled in stages, driven by measurements rather than done up front:

**1. Scale what exists (up to roughly tens of millions of rows)**
- Run several app instances behind a load balancer. Nothing in the app is stateful.
- Add connection pooling in front of Postgres (PgBouncer). Tune HikariCP pool sizes against database capacity.
- Route searches and reads to **read replicas**, with writes going to the primary.
- Replace offset pagination with **keyset (cursor) pagination** for deep pages (`where (created_at, id) < (:lastCreatedAt, :lastId)`). `OFFSET 100000` still scans 100k rows.
- Use exact counts only when needed. For large result sets, return an estimate or "more than 10,000".
- Add HTTP caching with the existing ETags (conditional GET → 304), and Redis for hot reads if profiling shows a need.
- Add rate limiting per client at the gateway.

**2. Dedicated search (when search becomes the bottleneck or needs relevance ranking)**
- Move search to **OpenSearch/Elasticsearch**: relevance scoring, typo tolerance, synonyms for skills, faceted counts ("120 candidates with Java in Bengaluru").
- PostgreSQL stays the source of truth. Changes reach the index through the **transactional outbox** pattern, or change data capture (Debezium → Kafka), so the database and index never drift because of a failed dual write.
- The `GET /candidates` contract stays the same, and only its implementation changes. That is a benefit of having kept filters behind one endpoint.

**3. Multi-tenancy and data volume**
- A recruitment product serves many client companies. Add a `tenant_id` to every table and every index, and enforce it in queries (or with Postgres row-level security).
- Partition large tables by tenant (hash). At the high end, shard by tenant (e.g. Citus) so each tenant's data lives together.
- Archive old, rejected candidates to cheaper storage.

**4. Operations**
- OpenTelemetry tracing across services, dashboards and alerts on latency and error SLOs.
- Zero-downtime migrations (expand/contract) are already possible because Flyway owns the schema.
- Run heavy work asynchronously through a queue: bulk imports, CV parsing, de-duplication.
- Split out services only along clear seams (search, ingestion/CV parsing, notifications) once teams or load justify it.

## Known limitations and next steps

- **Status transitions:** enforce valid pipeline moves (e.g. you cannot go from `REJECTED` to `HIRED`). PATCH currently accepts any status.
- **GDPR:** a hard-delete or anonymization endpoint and a retention policy for soft-deleted rows.
- **Audit trail:** who changed what and when (Hibernate Envers or an events table). Currently only timestamps are kept.
- **Authentication:** OAuth2/OIDC instead of Basic auth.
- **Duplicate detection** beyond exact email (fuzzy name and phone matching).
- **Phone numbers** are only format-checked. libphonenumber would normalize them to E.164.
