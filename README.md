# medi-app-backend

Backend for the medi-app mobile frontend.

A Spring Boot REST API that serves the [medi-app-mobile](https://github.com/Medi-App-Solution/med-due-mobile) Flutter application.

## Versions used

- Java 25
- Spring Boot 4.1.1
- Maven 3.9.16 (via Maven Wrapper)

## Architecture

The backend follows a layered (multi-tier) architecture to keep the code clean,
maintainable and scalable. Each layer has a single responsibility and only
depends on the layer directly below it.

```
┌─────────────────────────────────────────────────────────────┐
│  controller        REST endpoints, request/response mapping │
│  (HTTP layer)                                                │
├─────────────────────────────────────────────────────────────┤
│  service           Business logic and use cases             │
├─────────────────────────────────────────────────────────────┤
│  repository        Data access (Spring Data JPA)            │
├─────────────────────────────────────────────────────────────┤
│  model             DTOs (dto) and entities (entity)         │
├─────────────────────────────────────────────────────────────┤
│  exception         Global exception handling                │
├─────────────────────────────────────────────────────────────┤
│  config            Spring configuration                     │
└─────────────────────────────────────────────────────────────┘
```

### Package structure

```
src/main/java/com/medapp/backend
├── MedDueBackendApplication.java   # Application entry point
├── config/                         # Spring configuration (security, db, cors, ...)
├── controller/                     # REST controllers (HTTP layer)
├── service/                        # Business logic (use cases)
├── repository/                     # Data access (Spring Data repositories)
├── model/
│   ├── dto/                        # Data transfer objects
│   └── entity/                     # JPA entities
└── exception/                      # Custom exceptions + global handler
```

### Design decisions

- **Controller -> Service -> Repository** dependency flow. Controllers never
  access repositories directly.
- **DTOs** are used at the API boundary so internal entities are not exposed.
- **Global exception handler** returns a consistent JSON error shape to clients.
- The `repository` and `model/entity` packages are reserved for the upcoming
  data model (US-9) and database setup (US-10); they are currently empty.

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
- Info endpoint: `http://localhost:8080/api/v1/info`

### Build

```bash
./mvnw clean package
```

The runnable JAR is generated at `target/med-due-backend-0.0.1-SNAPSHOT.jar`.

## Configuration

Configuration lives in `src/main/resources/application.yml`. Sensitive values
(e.g. database credentials) should be provided via environment variables and
must never be committed to the repository.
