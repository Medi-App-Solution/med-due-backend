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

Load the environment and start the application:

```bash
set -a
. ./.env
set +a
./mvnw spring-boot:run
```

Flyway applies `src/main/resources/db/migration` automatically on startup. The
service is available at `http://localhost:8080`.

Optionally insert development data:

```bash
PGPASSWORD="$DB_PASSWORD" psql \
  -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" \
  -v ON_ERROR_STOP=1 -f db/seed.sql
```

The seed file contains a local-only demo account:
`demo@med-due.local` / `demo-password`.

Verify the schema:

```bash
PGPASSWORD="$DB_PASSWORD" psql \
  -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" \
  -c '\dt'
PGPASSWORD="$DB_PASSWORD" psql \
  -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" \
  -c 'SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank'
```

Stop the container:

```bash
docker compose down
```

Add `-v` only when you also want to delete the local database volume.

## Existing PostgreSQL server

### 1. Create the application role and grants

The database and `med_due_owner` role are prerequisites. Connect to the
application database as a PostgreSQL administrator (for example, the `postgres`
superuser) and run the initialization SQL:

```bash
set -a
. ./.env
set +a

PGPASSWORD='<postgres-admin-password>' psql \
  -h "$DB_HOST" -p "$DB_PORT" -U '<admin-user>' -d "$DB_NAME" \
  -v ON_ERROR_STOP=1 -f db/init/10-create-app-user.sql
```

The SQL is idempotent and creates or updates:

- `med_due_app` as a non-superuser runtime role,
- `CONNECT`, schema usage, table DML and sequence grants for the app role,
- default privileges so future Flyway-created tables are usable by the app role.

Use `.pgpass` or a password manager instead of leaving `PGPASSWORD` in shell
history where possible.

### 2. Run migrations

Flyway runs automatically when the application starts. Provide the database
environment variables to the deployed process (container or service manager):

```bash
export DB_HOST='<server-host>'
export DB_PORT=5432
export DB_NAME=med_due
export DB_USER=med_due_app
export DB_PASSWORD='<app-password>'
export SPRING_FLYWAY_USER=med_due_owner
export SPRING_FLYWAY_PASSWORD='<owner-password>'
```

Do not put these values in the repository or in a committed Compose file.

### 3. Seed development data

Only for local or shared development databases:

```bash
PGPASSWORD="$DB_PASSWORD" psql \
  -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" \
  -v ON_ERROR_STOP=1 -f db/seed.sql
```

### 4. Verify the connection

```bash
PGPASSWORD="$DB_PASSWORD" psql \
  -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" \
  -c '\dt'
```

Expected tables:

- `users`
- `medications`
- `medication_user`
- `notifications`
- `device_tokens`
- `flyway_schema_history`

Verify that the runtime role cannot create schema objects:

```bash
PGPASSWORD="$DB_PASSWORD" psql \
  -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" \
  -c 'CREATE TABLE should_fail (id BIGINT)'
```

The command must fail with a permission error.

## Migration workflow

- Never edit an applied migration.
- Add changes as new files under `src/main/resources/db/migration`, for example
  `V2__add_medication_quantity.sql`.
- Run the application or a deployment with Flyway enabled to apply pending
  migrations.
- Flyway records applied versions in `flyway_schema_history`.
- If a database was previously created manually from an older schema, do not
  point Flyway at it blindly. Recreate it or baseline it deliberately before
  enabling migrations.

## Credentials and handover

- Generate separate strong passwords for the owner and app roles.
- Store them in a password manager and share them only through an agreed secure
  channel.
- Never commit `.env`, database dumps, or passwords.
- Rotate credentials after team membership changes.

Database backups are covered by US-13 and are outside this setup.
