# Database setup

The backend uses PostgreSQL for persistent data, Flyway for versioned schema
migrations and Spring Data JPA for persistence. Flyway is the source of truth
for the schema; Hibernate only validates the mapping with
`spring.jpa.hibernate.ddl-auto=validate`.

## Prerequisites

- PostgreSQL 18.6 is already installed and reachable. PostgreSQL 18 is the
  current stable major; check the
  [official versioning page](https://www.postgresql.org/support/versioning/)
  before changing the version.
- For an existing server: the `med_due` database and `med_due_owner` role
  already exist, and an administrative PostgreSQL role can create roles and
  grant privileges.
- Network access, TLS and firewall rules are managed by the environment.
- For the local Docker setup: Docker Compose and JDK 25.

Installing PostgreSQL, configuring `postgresql.conf` / `pg_hba.conf`, and
managing firewalls are outside this project's setup.

## Roles and privileges

| Role | Purpose | Privileges |
| --- | --- | --- |
| `med_due_owner` | Owns the database and runs Flyway migrations | Database/schema owner, DDL |
| `med_due_app` | Runtime application connections | `CONNECT`, schema usage, table DML, sequence usage |

The application uses `med_due_app` for runtime queries and `med_due_owner` only
for Flyway migrations. The owner password is supplied through
`SPRING_FLYWAY_USER` / `SPRING_FLYWAY_PASSWORD`; it is not stored in the repository.
On a prepared server, `med_due_owner` must already exist and
`db/init/10-create-app-user.sql` creates the app role and its grants. In the local
Docker setup, Compose creates the owner and database automatically.

## Configuration

Copy `.env.example` to `.env` and replace every placeholder:

```bash
cp .env.example .env
```

| Variable | Purpose |
| --- | --- |
| `DB_HOST` | PostgreSQL host. |
| `DB_PORT` | PostgreSQL port, normally `5432`. |
| `DB_NAME` | Application database, normally `med_due`. |
| `DB_USER` | Runtime application role, normally `med_due_app`. |
| `DB_PASSWORD` | Runtime application password. |
| `SPRING_FLYWAY_USER` | Migration owner role, normally `med_due_owner`. |
| `SPRING_FLYWAY_PASSWORD` | Migration owner password. |

`.env` is ignored by Git. Never commit real credentials.

## Local development with Docker

The local image is based on the latest stable PostgreSQL patch
(`postgres:18.6-alpine`) and is built from
[`db/postgres.Dockerfile`](../db/postgres.Dockerfile). On first database initialization,
`db/init/10-create-app-user.sql` creates the app role and its grants; Compose
creates the owner and database from the environment variables.

Start PostgreSQL:

```bash
docker compose up -d --build
```

Start the application from the project root:

```bash
./mvnw spring-boot:run
```

Spring Boot imports `.env` automatically; Compose reads the same file. Flyway
applies `src/main/resources/db/migration` automatically on startup. The
service is available at `http://localhost:8080`.

The seed file contains a local-only demo account:
`demo@med-due.local` / `demo-password`.

Stop the container:

```bash
docker compose down
```

Add `-v` only when you also want to delete the local database volume.
Initialization SQL runs only when the volume is first created. If you change
credentials in `.env` afterwards, recreate the volume with
`docker compose down -v && docker compose up -d --build`.

PostgreSQL 18 stores its cluster below `/var/lib/postgresql/<major>/docker`,
so the Compose volume mounts `/var/lib/postgresql`. Remove a volume created by
an older Compose file before starting the database:

```bash
docker compose down -v
docker compose up -d --build
```

