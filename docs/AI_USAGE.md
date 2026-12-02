# AI-assisted development

## Tools

- **Claude Code** (Anthropic, Claude Opus model) in VS Code, used as a coding agent that can read and write files and run commands (Maven, Docker, curl) in the project.
- **Spring Initializr** for the project skeleton.

## Where and how AI was used

| Area | How AI was used |
|---|---|
| Planning | Turned the assignment brief into a plan: stack, data model, API shape, test strategy, scaling section. |
| Scaffolding | Generated the Spring Boot project through Spring Initializr, then adjusted the pom. |
| Implementation | Wrote the entity, Flyway migrations, specifications, service, controller, error handler, security and logging filter. |
| Tests | Wrote the unit, web-slice and Testcontainers integration tests, including the table-driven search tests. |
| Verification | Ran the build, the tests and a Docker Compose smoke test with curl, and inspected the generated SQL. |
| Documentation | Drafted the README and DESIGN.md. |

The AI was given the goal and constraints, not line-by-line instructions. Every step was checked against something objective: the compiler, the test suite, the running application, or the SQL Hibernate actually generated.

## How the output was validated

1. **Compile and test on every change.** `./mvnw verify` runs 61 tests, including integration tests against a real PostgreSQL in Docker.
2. **Real database rather than mocks for queries.** Search behaviour was tested on PostgreSQL via Testcontainers, not H2, so the SQL that was tested is the SQL that runs in production.
3. **Reading the logs, not just the test results.** (See the firewall bug below: a test passed while the application was doing the wrong thing.)
4. **Inspecting generated SQL.** Hibernate SQL logging was turned on to confirm that a page of results loads skills in one query (`candidate_id = any(?)`), and that the `@SQLRestriction` soft-delete filter appears in every query.
5. **Manual smoke test of the real stack.** `docker compose up --build`, then curl: create (201 + Location + ETag), validation errors (400 with field list), filtering, viewer write attempt (403), Swagger UI, and the JSON log output.

## Problems found in AI or tool output, and what was changed

These all happened during development and were caught by the validation steps above:

1. **A security test passed for the wrong reason.** The AI's first test for log-injection protection sent a correlation-id header containing a newline and only checked that the header wasn't echoed back. The test passed. But reading the test logs showed an `ERROR Unhandled error`: Spring Security's firewall had rejected the request, and the catch-all handler turned it into an **HTTP 500**. Fix: a dedicated handler returns **400** for `RequestRejectedException`. The test was split into two that also assert the status code: one for the firewall case, and one that checks our own filter replaces an unsafe-but-printable value.
2. **The generated build file didn't resolve.** Spring Initializr wrote the parent version as `4.2.0.RELEASE`, which isn't published to Maven Central (the artifact is `4.2.0`). It was diagnosed from the Maven error and corrected.
3. **A non-reproducible test dependency.** The generated Testcontainers config used `postgres:latest`. This was pinned to `postgres:17-alpine` so tests and Docker Compose use the same, fixed version.
4. **Pointless generated code.** The first version of the exception handler contained an unused constant added only to "use" an import. It was removed.
5. **An API ambiguity.** A Mockito `verify(repository).delete(any())` didn't compile because Spring Data 4 added a second `delete` overload. It was made explicit (`any(Candidate.class)`).
6. **Environment mismatch.** The initial plan proposed Java 21. The machine had JDK 17, so the project targets 17. Nothing in the code needed 21.
7. **Unused test dependencies.** Initializr added starter test modules (actuator-test, data-jpa-test, flyway-test, validation-test) that the tests don't use. They were removed to keep the build lean.

## Design decisions made deliberately, with alternatives considered

- **Testcontainers instead of H2** for database tests. H2 is the common suggestion, but it can't run the PostgreSQL-specific parts of this design (partial unique index, `pg_trgm`).
- **A hand-written mapper instead of MapStruct.** For one entity, a 40-line mapper is easier to read and debug than generated code.
- **`If-Match`/ETag optimistic locking instead of a version field in the body.** It is more standard HTTP, and it makes a missing version an explicit 428 instead of a silent overwrite.
- **Skills as a value table instead of a skills master table.** It is simpler now, and the upgrade path is documented in DESIGN.md.

## Where I chose not to follow an AI recommendation

After reviewing the design, I changed two things the AI had decided differently:

1. **Added a PATCH endpoint.** The AI's design was deliberately PUT-only (full replace) and listed PATCH as a "next step". I disagreed: the most common edit in a recruitment tool is moving a candidate through the pipeline. With PUT only, that means resending the whole record, which is clumsy for clients and risks overwriting fields by accident. I had PATCH added with the same rules as PUT (`If-Match` required, same validation and email uniqueness), plus tests for each rule. One of those tests checks that changing only the skills still bumps the version, so concurrent edits are still detected.
2. **Fixed createdAt/updatedAt on new records.** The AI used Hibernate's `@CreationTimestamp` and `@UpdateTimestamp`. During the smoke test the AI pointed out that these read the clock separately, so a brand-new candidate came back with `updatedAt` a few microseconds after `createdAt`. That looks like the record was modified when it wasn't. I decided to fix it: both values now come from a single instant set in `@PrePersist`, truncated to PostgreSQL's microsecond precision. An integration test asserts they are equal.

## My review process

I used the AI as an implementation agent and spent my review time at the design level:

- I reviewed the plan before any code was written (stack, data model, API shape, testing approach, scaling section).
- I reviewed the resulting design document, and the design choices the AI surfaced, and decided which to change (above).
- For correctness of the code itself, I relied on the verification described in "How the output was validated": the automated test suite (unit, web layer and integration tests against real PostgreSQL), the Docker smoke test and the SQL inspection, rather than reading every line myself.

That was a deliberate trade-off given my time. The weakness is that tests only prove what they check: the firewall bug above passed its original test. That is why the validation leaned on reading logs and generated SQL, not just green tests.

## Reflections

The biggest benefit was **speed**. The project skeleton, boilerplate (DTOs, mapper, exception handling, security configuration), Docker setup and especially the table-driven search tests would have taken much longer by hand. That left my time for the decisions that matter: the API contract, the data model, concurrency handling, and what to change after review.
