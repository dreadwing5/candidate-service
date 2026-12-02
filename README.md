# Candidate Service

A REST API for managing job candidates: create, view, update, delete, free-text search and multi-criteria filtering, persisted in PostgreSQL.

**Stack:** Java 17 · Spring Boot 4.2 · Spring Data JPA (Hibernate 7) · PostgreSQL 17 · Flyway · Spring Security · springdoc-openapi · JUnit 5 · Mockito · Testcontainers

- Design and trade-offs: [docs/DESIGN.md](docs/DESIGN.md)
- How AI was used: [docs/AI_USAGE.md](docs/AI_USAGE.md)

## Running it

### Option 1: everything in Docker (only Docker needed)

```bash
docker compose up --build
```

The API is at http://localhost:8080 and Swagger UI at http://localhost:8080/swagger-ui.html. Stop it with `docker compose down` (add `-v` to also delete the data).

### Option 2: app on the host, database in Docker (JDK 17+ and Docker)

```bash
docker compose up -d postgres
./mvnw spring-boot:run          # Windows: mvnw.cmd spring-boot:run
```

Connection settings can be overridden with `DB_URL`, `DB_USERNAME` and `DB_PASSWORD`.

### Option 3: zero setup for development

```bash
./mvnw spring-boot:test-run
```

Starts the app with a throwaway PostgreSQL container managed by Testcontainers.

### Credentials

HTTP Basic, two demo users (override with `APP_RECRUITER_*` / `APP_VIEWER_*` environment variables):

| User | Password | Can |
|---|---|---|
| `recruiter` | `recruiter-pass` | everything |
| `viewer` | `viewer-pass` | read and search only |

In Swagger UI, click **Authorize** first.

## API

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/v1/candidates` | Create → `201`, `Location` and `ETag` headers |
| `GET` | `/api/v1/candidates/{id}` | Fetch one → `ETag` carries the version |
| `PUT` | `/api/v1/candidates/{id}` | Full replace. Requires `If-Match: "<etag>"` |
| `PATCH` | `/api/v1/candidates/{id}` | Change only the fields sent, e.g. `{"status":"INTERVIEWING"}`. Requires `If-Match` |
| `DELETE` | `/api/v1/candidates/{id}` | Soft delete → `204` |
| `GET` | `/api/v1/candidates` | Search, filter, sort and paginate |

Search parameters (all optional, combined with AND):

| Parameter | Example | Meaning |
|---|---|---|
| `q` | `q=jane acme` | Every word must match name, email, title or company |
| `status` | `status=NEW,SCREENING` | Any of the statuses |
| `source` | `source=REFERRAL` | |
| `skills` | `skills=java,spring` | Must have **all** of them (case-insensitive) |
| `city`, `country` | `city=bengaluru` | Exact match, case-insensitive |
| `minExperience`, `maxExperience` | `minExperience=3` | Years, inclusive |
| `maxNoticePeriodDays` | `maxNoticePeriodDays=30` | |
| `page`, `size`, `sort` | `sort=yearsOfExperience,desc` | `size` max 100. Sortable: `createdAt`, `updatedAt`, `lastName`, `yearsOfExperience`, `noticePeriodDays` |

### Example session

```bash
# Create
curl -i -u recruiter:recruiter-pass -H 'Content-Type: application/json' \
  -X POST localhost:8080/api/v1/candidates -d '{
    "firstName": "Asha", "lastName": "Rao", "email": "asha.rao@example.com",
    "currentTitle": "Backend Engineer", "currentCompany": "Acme",
    "city": "Bengaluru", "country": "India",
    "yearsOfExperience": 6, "noticePeriodDays": 30,
    "status": "NEW", "source": "REFERRAL", "skills": ["Java", "Spring", "SQL"]
  }'

# Search
curl -u viewer:viewer-pass 'localhost:8080/api/v1/candidates?skills=java&country=india&minExperience=5&sort=yearsOfExperience,desc'

# Update: send back the ETag you received
curl -u recruiter:recruiter-pass -H 'Content-Type: application/json' -H 'If-Match: "0"' \
  -X PUT localhost:8080/api/v1/candidates/<id> -d '{ ...full candidate... }'

# Partial update: move the candidate along the pipeline
curl -u recruiter:recruiter-pass -H 'Content-Type: application/json' -H 'If-Match: "1"'   -X PATCH localhost:8080/api/v1/candidates/<id> -d '{"status": "INTERVIEWING"}'
```

Errors are returned as `application/problem+json` (RFC 9457):

```json
{
  "status": 400,
  "title": "Validation failed",
  "detail": "One or more fields are invalid",
  "errors": [{ "field": "email", "message": "must be a well-formed email address" }]
}
```

| Status | When |
|---|---|
| 400 | Invalid body, parameter, sort field or malformed id |
| 401 / 403 | Missing credentials / role not allowed |
| 404 | Candidate does not exist (or was deleted) |
| 409 | Email already used by another active candidate |
| 412 | `If-Match` is stale: someone else updated the candidate |
| 428 | `PUT` or `PATCH` without `If-Match` |

## Tests

```bash
./mvnw verify
```

Docker must be running: integration tests use a real PostgreSQL through Testcontainers. The coverage report is written to `target/site/jacoco/index.html`.

| Suite | What it covers |
|---|---|
| `CandidateServiceTest` | Business rules with a mocked repository (unit) |
| `CandidateControllerTest` | Validation, error format, security rules, headers (web slice) |
| `CandidateApiIntegrationTest` | Full CRUD lifecycle, PATCH, duplicates, optimistic locking, timestamps (PostgreSQL) |
| `CandidateSearchIntegrationTest` | Every filter, combinations, sorting, paging (PostgreSQL) |
| `CandidateSpecificationsTest` | LIKE-wildcard escaping |

## Project layout

```
src/main/java/com/example/candidates
├── api/          REST controller, request/response records, mapper, error handler
├── service/      business rules and transactions, domain exceptions
├── repository/   Spring Data repository and search Specifications
├── domain/       JPA entity and enums
└── config/       security, correlation-id filter, OpenAPI, clock
src/main/resources/db/migration   Flyway SQL migrations (schema + indexes)
```
