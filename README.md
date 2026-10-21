# medi-app-backend

Backend for the medi-app mobile frontend.

A Spring Boot REST API that serves the [medi-app-mobile](https://github.com/Medi-App-Solution/med-due-mobile) Flutter application.

## Versions used

- Java 25
- Spring Boot 4.1.1
- Spring Modulith 2.1.1
- Maven 3.9.16 (via Maven Wrapper)

## Architecture

The backend follows a modular monolith architecture built with
[Spring Modulith](https://spring.io/projects/spring-modulith). Each business
capability lives in its own module with a well-defined boundary, while all
modules are still built and deployed as a single application.

```
┌──────────────────────────────────────────────────────────────┐
│  home        application info endpoint (/api/v1/info)        │
├──────────────────────────────────────────────────────────────┤
│  shared      cross-cutting infrastructure (OPEN module)      │
│              e.g. global exception handling                  │
└──────────────────────────────────────────────────────────────┘
```

### Package structure

```
src/main/java/com/medapp/backend
├── MedDueBackendApplication.java   # Application entry point
├── home/                           # Home module (feature)
│   ├── HomeController.java         # REST controller (HTTP layer)
│   ├── HomeService.java            # Business logic
│   └── AppInfo.java                # Module-local DTO
└── shared/                         # Shared module (cross-cutting)
    ├── package-info.java           # @ApplicationModule(type = OPEN)
    └── exception/                  # Global exception handling
```

### Design decisions

- **Package by feature**: each module (`home`, `shared`) encapsulates its own
  controllers, services and DTOs. Sub-packages are module-internal and must not
  be accessed from other modules.
- **Module boundaries** are enforced and verified by Spring Modulith. A module
  may only depend on the public API of another module.
- **Shared module**: `shared` is declared as an `OPEN` module because it
  provides cross-cutting infrastructure (e.g. exception handling) that every
  feature module may use.
- **Global exception handler** returns a consistent JSON error shape to clients,
  so internal types are not exposed at the API boundary.

## Data model

The normalized PostgreSQL data model is documented in
[`docs/data-model.md`](docs/data-model.md) and implemented in
[`db/schema.sql`](db/schema.sql).

| Table | Purpose |
| --- | --- |
| `users` | User accounts identified by email and secured with password hashes. |
| `medications` | Shared medication catalog with an optional unique GTIN. |
| `medication_user` | A user's medication entry with its disposal date and comments. |
| `notifications` | Scheduled disposal-date reminders for a user's medication entry. |
| `device_tokens` | Push-notification tokens registered by users. |

The connection table is named `medication_user` (the `stock` table mentioned in
issue #10). Server provisioning, database roles and seed data are handled by
issue #10; `db/schema.sql` is the authoritative table definition.

## Local setup

### Prerequisites

- JDK 25

### Run locally

```bash
./mvnw spring-boot:run
```

The application starts on `http://localhost:8080`.

### Verify

- Health endpoint: `http://localhost:8080/actuator/health`
- Actuator info endpoint: `http://localhost:8080/actuator/info`
- Application info endpoint: `http://localhost:8080/api/v1/info`

### Build

```bash
./mvnw clean package
```

The runnable JAR is generated at `target/med-due-backend-0.0.1-SNAPSHOT.jar`.

### Build the Docker image locally

```bash
docker build -t med-due-backend:local .
docker run --rm -p 8080:8080 med-due-backend:local
```

## CI/CD build pipeline

The `.github/workflows/build.yml` GitHub Actions workflow runs on every push and
pull request targeting `main`:

1. **Compile, test and package** – sets up JDK 25 and runs
   `./mvnw clean verify`, compiling the application, running the test suite
   (including the Spring Modulith module-boundary tests) and packaging the
   Spring Boot JAR. The resulting JAR is uploaded as a workflow artifact.
2. **Build and publish Docker image** – builds the multi-stage `Dockerfile`
   (Maven build stage + minimal JRE runtime stage). On pushes to `main` the
   image is published to the GitHub Container Registry at
   `ghcr.io/medi-app-solution/med-due-backend`, tagged with the branch name,
   the short commit SHA and `latest`. Pull request builds only verify that the
   image builds successfully and are not pushed.

## Configuration

Configuration lives in `src/main/resources/application.yml`. Sensitive values
(e.g. database credentials) should be provided via environment variables and
must never be committed to the repository.
