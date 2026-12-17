# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

- `medications` contains only the official catalog. Medication entries store their own
  name and link to the catalog with the new optional `gtin` field, which is also
  returned. Flyway V5 moves existing data. Two packs of the same medication can have
  the same disposal date, so `PUT /api/v1/medications/{id}` no longer returns `409`.
- Swagger UI at `/swagger-ui.html` and the OpenAPI description at `/v3/api-docs`,
  for local development. Off unless `SWAGGER_ENABLED=true`.
- The medication catalog is filled automatically with all medicines authorised in
  Switzerland (Swissmedic open data), so scanned Swiss barcodes return a name. See
  `docs/medication-catalog.md`. `CATALOG_IMPORT_ENABLED=false` turns it off.
- `POST /api/auth/logout` revokes the token used for the request. Tokens now carry
  a unique ID (`jti`); revoked IDs are stored in `revoked_tokens` (Flyway V3) until
  the token expires. Tokens issued before this version have no ID and are rejected
  with `401`, so users have to sign in again once.
- Renaming a medication entry no longer renames the shared catalog medication for
  other users.
- Medication entries reject NUL characters, names made only of Unicode spaces,
  disposal dates outside the years 1900 to 9999 and comments over 2000
  characters with `400`.
- Malformed JSON, invalid field values, non-numeric IDs and invalid sort
  parameters return the common JSON error with a helpful message. It names the
  field when one is known.
- `POST /api/v1/barcodes/lookup` decodes scanned GS1, EAN and UPC barcodes and QR
  codes with a GS1 Digital Link. It returns GTIN, medication name, disposal date,
  batch and serial number.
- Push notifications for disposal dates: `PUT` and `DELETE /api/v1/device-tokens`
  manage the FCM tokens of a user, and a daily job sends a reminder on the
  disposal date. Configured with `FCM_PROJECT_ID` and `FCM_CREDENTIALS_FILE`.
  Migration `V4` adds `notifications.claimed_at`.
- Local automation via `Makefile` for lint, formatting, build, unit and
  integration tests, database lifecycle, application start and container build.
- `scripts/setup-env.sh` creates `.env` with generated database passwords and
  a JWT secret, and validates required runtime values without overwriting an
  existing file.
- `docs/automation.md` documents the targets, runtime variables, build
  variables and the release trigger.
- Integration test setup with Maven failsafe (`*IT` classes, `-DskipUTs` /
  `-DskipITs` to run one kind only), a `StatusServiceTests` unit test and a
  `StatusControllerIT` integration test.
- CI split into a PR gate (`pr-gate.yml`) and a `main` workflow (`main.yml`).
  The PR gate fills the Maven cache in a warmup job, then one test job
  compiles and runs unit and integration tests as parallel steps. The `main` workflow packages the JAR and publishes the Docker image.
  The JDK version comes from the `JAVA_VERSION` repository variable.
- Normalized PostgreSQL data model for users, medications, the
  `medication_user` inventory connection, notifications and device tokens,
  documented with an ER diagram in `docs/data-model.md`.
- Initial Flyway migration
  (`src/main/resources/db/migration/V1__initial_schema.sql`) with primary/foreign
  keys, GTIN and status checks, unique and lookup indexes, and `updated_at`
  triggers.
- Spring Data JPA setup with Flyway; Hibernate validates the schema instead of
  generating it.
- PostgreSQL 18.6 Docker Compose development environment built from a database
  Dockerfile, with initialization SQL, development seed data and `.env.example`.
- Database setup documentation covering local development, existing-server
  role/grant setup, migrations and connection verification.
- README section linking the data model documentation and database setup
  instructions.
- CI build pipeline (`.github/workflows/build.yml`): compiles, tests and
  packages the backend with Maven on every push/PR to `main`, uploads the
  JAR as a build artifact and builds/publishes a Docker image to the GitHub
  Container Registry (`ghcr.io/medi-app-solution/med-due-backend`).
- Multi-stage `Dockerfile` (JDK build stage, minimal JRE runtime stage,
  non-root user) and `.dockerignore` for packaging the backend as a
  deployable container image.
- README updated with local Docker build/run instructions and a
  description of the CI/CD build pipeline.
- Basic Spring Boot backend project (Maven, Java 25, Spring Boot 4.1.1).
- Spring Modulith 2.1.1 with a modular monolith package structure (`home`, `shared`).
- Modularity verification test enforcing module boundaries.
- `GET /api/v1/info` endpoint returning application information.
- Spring Boot Actuator endpoints (`health`, `info`); `info` exposes application details via an `InfoContributor` and build metadata via `build-info`.
- Global exception handler with a consistent JSON error response.
- README with architecture documentation and local setup instructions.
