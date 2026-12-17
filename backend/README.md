# Teaching Allocation System - Backend

Backend service for the Teaching Allocation System built with Spring Boot and Java 21.

## Prerequisites

- Java 21 (JDK 21)
- Maven wrapper is included (`./mvnw`)

## Running the Application

Local environment variables can be kept in `backend/.env` (see `backend/.env.example`). Spring loads `backend/.env` automatically whether you start the backend from `backend/` or the repository root.

To start the backend application locally:

```bash
./mvnw spring-boot:run
```

On Windows:

```cmd
mvnw.cmd spring-boot:run
```

The application runs on `http://localhost:8080`.

## OpenAPI Documentation

- Swagger UI: http://localhost:8080/swagger-ui/index.html
- OpenAPI JSON: http://localhost:8080/v3/api-docs

## Running Tests

To run the automated test suite:

```bash
./mvnw test
```

### Testing Conventions

- **Controllers:** `@WebMvcTest` with mocked services (`@MockitoBean`) to test routing, request validation, serialization, and HTTP error mapping.
- **Repositories:** `@DataJpaTest` extending `RepositoryTestBase` (uses the shared PostgreSQL Testcontainers instance and Flyway migrations, without loading the full application context).
- **Pure business logic & services:** Plain unit tests with JUnit 5 and Mockito (no Spring context).
- **Multi-layer / end-to-end persistence flows:** Integration tests extending `IntegrationTestBase` (`@SpringBootTest`, shared PostgreSQL container, and shared mutable `Clock` bean via `setNow(...)`). Do not declare per-class `PostgreSQLContainer` instances or override `@SpringBootTest(properties = ...)` so Spring's context cache is reused across test classes.

## API Endpoints

### 1. Health Endpoint

System health check endpoint that verifies the application and its dependencies (including the database connection).

- **URL:** `/api/v1/health`
- **Method:** `GET`
- **Authentication:** None (Public)
- **Response HTTP Code:** `200 OK` when healthy (`status: "UP"`), `503 Service Unavailable` when unhealthy (e.g. `status: "DOWN"` if the database is unreachable)
- **Response Format:** `application/json`

**Curl Example:**

```bash
curl -i http://localhost:8080/api/v1/health
```

### 2. Teacher List Endpoint

Returns a paginated list of academic teachers with the active primary employment.

- **URL:** `/api/v1/teachers`
- **Method:** `GET`
- **Authentication:** None (Public)
- **Response HTTP Code:** `200 OK`
- **Query Parameters:**
  - `page` — zero-based page number, default `0`
  - `size` — page size from `1` to `100`, default `20`
  - `sort` — `field` or `field:direction` (`asc` or `desc`, default `asc`), for example `lastName:asc`; for several fields repeat the parameter or separate them with commas (`lastName:asc,firstName:asc`)
  - Supported fields: `id`, `firstName`, `lastName`, `email`, `active`, `degreeCode`, `unitName`, `positionName`

**Curl Example:**

```bash
curl -i "http://localhost:8080/api/v1/teachers?page=0&size=20&sort=lastName:asc&sort=firstName:asc"
```

### 3. Course Endpoints

Course catalogue: paginated list, details, create, full update and
activation state changes. Errors are returned as problem+json with a stable
`code` (see `ErrorCode`); write endpoints additionally use `409 CONFLICT`
for duplicate code/USOS id and for stale versions.

#### List courses

- **URL:** `/api/v1/courses`
- **Method:** `GET`
- **Response HTTP Code:** `200 OK`
- **Query Parameters:**
  - `unitId` — only courses of this unit
  - `active` — filter by the active flag
  - `q` — case-insensitive search over `code`, `name` and `nameEn`
  - `page` — zero-based page number, default `0`
  - `size` — page size from `1` to `100`, default `20`
  - `sort` — `field` or `field:direction` (`asc` or `desc`, default `asc`), for example `name:asc`; for several fields repeat the parameter or separate them with commas
  - Supported fields: `id`, `code`, `name`, `nameEn`, `ects`, `active`, `unitName`

#### Course details

- **URL:** `/api/v1/courses/{id}`
- **Method:** `GET`
- **Response HTTP Code:** `200 OK` (`404` when the course does not exist)
- Returns the catalogue fields, unit, minimum degree, planned `classHours`
  and the current `version` (needed for the update endpoint).

#### Create course

- **URL:** `/api/v1/courses`
- **Method:** `POST`
- **Response HTTP Code:** `201 Created`, `Location` header with the new URL
- The body carries `unitId`, `code`, `name`, `nameEn`, `ects`, `usosId`,
  `minDegreeId` (optional) and `classHours` (list of `classTypeId` +
  `hours`). A new course is active by default.

#### Update course

- **URL:** `/api/v1/courses/{id}`
- **Method:** `PUT`
- **Response HTTP Codes:** `200 OK`, `409` on stale `version`, duplicate code/USOS id, or a removed class type still used by groups
- Same body as create plus the `version` read with the details. The update
  fully replaces the course fields and its `classHours`.

#### Activate / deactivate course

- **URL:** `/api/v1/courses/{id}/activate`, `/api/v1/courses/{id}/deactivate`
- **Method:** `POST`
- **Response HTTP Codes:** `200 OK` with the updated course,
  `409` when the course is already in the requested state

**Curl Example:**

```bash
curl -i "http://localhost:8080/api/v1/courses?q=alg&active=true&sort=name:asc"
curl -i -X POST http://localhost:8080/api/v1/courses \
  -H "Content-Type: application/json" \
  -d '{"unitId":1,"code":"INF-101","name":"Algorytmy","ects":5.0,"classHours":[{"classTypeId":1,"hours":30.0}]}'
curl -i -X POST http://localhost:8080/api/v1/courses/7/activate
```
