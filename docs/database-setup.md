# Database setup

The backend uses PostgreSQL for persistent data, Flyway for versioned schema
migrations and Spring Data JPA for persistence. Flyway is the source of truth
for the schema; Hibernate only validates the mapping with
`spring.jpa.hibernate.ddl-auto=validate`.

## Roles and privileges

| Role | Purpose | Privileges |
| --- | --- | --- |
| `med_due_owner` | Owns the database and runs Flyway migrations | Database/schema owner, DDL |
| `med_due_app` | Runtime application connections | `CONNECT`, schema usage, table DML, sequence usage |

The application uses `med_due_app` for runtime queries and `med_due_owner` only
for Flyway migrations. The owner password is supplied through
`SPRING_FLYWAY_USER` / `SPRING_FLYWAY_PASSWORD`; it is not stored in the repository.
On a server, the database setup script creates `med_due_owner` as a dedicated
non-superuser login. In the local Docker setup it is the container's bootstrap
user, which is acceptable for local development only.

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

PostgreSQL 18 is the current stable major and the local image is pinned to the
latest stable patch (`postgres:18.6-alpine`). Check the
[official versioning page](https://www.postgresql.org/support/versioning/) before
updating the image or server packages.

Start PostgreSQL 18:

```bash
docker compose up -d
```

The container initialization creates `med_due_owner`, `med_due_app`, the
`med_due` database and the required grants. Load the environment and start the
application:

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

## Hetzner server setup

The commands below assume a Debian/Ubuntu host with PostgreSQL 18 installed via
the PostgreSQL Apt repository. Adapt package names and service management for
the actual server image.

### 1. Install PostgreSQL

```bash
sudo apt update
sudo apt install -y postgresql-common
sudo /usr/share/postgresql-common/pgdg/apt.postgresql.org.sh
sudo apt install -y postgresql-18 postgresql-client-18
```

If the server is NixOS, declare PostgreSQL 18 through the server's NixOS
configuration instead of using `apt`, for example:

```nix
services.postgresql = {
  enable = true;
  package = pkgs.postgresql_18;
  enableTCPIP = true;
  authentication = ''
    hostssl med_due med_due_owner all scram-sha-256
    hostssl med_due med_due_app all scram-sha-256
  '';
  settings = {
    listen_addresses = "*";
    password_encryption = "scram-sha-256";
  };
};
```

Restrict the actual source addresses in `pg_hba.conf` and in both firewalls; do
not leave `all` as the source in a production configuration.

### 2. Configure PostgreSQL

Set the following in `postgresql.conf` (or the equivalent NixOS settings):

```conf
listen_addresses = '*'
password_encryption = 'scram-sha-256'
```

Restrict `pg_hba.conf` entries to the team's source ranges. Prefer TLS:

```conf
hostssl med_due med_due_owner <team-cidr> scram-sha-256
hostssl med_due med_due_app   <team-cidr> scram-sha-256
```

Use `host` instead of `hostssl` only if TLS is intentionally not enabled. Reload
PostgreSQL after changing the configuration:

```bash
sudo systemctl reload postgresql
```

### 3. Create roles, database and grants

Run the database setup script from a trusted admin machine or from the server:

```bash
set -a
. ./.env
set +a

export PGPASSWORD='<postgres-admin-password>'
export PG_ADMIN_URL='postgresql://postgres@<server-host>:5432/postgres'
./db/scripts/setup-database.sh
```

The script is idempotent and creates:

- `med_due_owner` as the database owner and Flyway role,
- `med_due_app` as a non-superuser runtime role,
- the `med_due` database,
- schema, table and sequence grants for the app role,
- default privileges so future Flyway-created tables are usable by the app role.

Use `.pgpass` or a password manager instead of leaving `PGPASSWORD` in shell
history where possible.

### 4. Restrict network access

UFW example:

```bash
sudo ufw default deny incoming
sudo ufw allow from <admin-ip> to any port 22 proto tcp
sudo ufw allow from <team-cidr> to any port 5432 proto tcp
sudo ufw enable
sudo ufw status verbose
```

In the Hetzner Cloud Firewall:

- allow SSH only from administrator addresses,
- allow TCP 5432 only from the team's addresses,
- deny all other inbound traffic.

Keep the rules in both firewalls consistent. Port 5432 must not be open to the
public internet.

### 5. Run migrations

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

### 6. Seed development data

Only for local or shared development databases:

```bash
PGPASSWORD="$DB_PASSWORD" psql \
  -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" \
  -v ON_ERROR_STOP=1 -f db/seed.sql
```

### 7. Verify the connection

From an allowlisted machine:

```bash
PGPASSWORD="$DB_PASSWORD" psql \
  "host=$DB_HOST port=$DB_PORT dbname=$DB_NAME user=$DB_USER sslmode=require" \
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
  "host=$DB_HOST port=$DB_PORT dbname=$DB_NAME user=$DB_USER sslmode=require" \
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
