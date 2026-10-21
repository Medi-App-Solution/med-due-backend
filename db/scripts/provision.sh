#!/usr/bin/env bash
set -euo pipefail

: "${DB_NAME:?DB_NAME is required}"
: "${DB_USER:?DB_USER is required}"
: "${DB_PASSWORD:?DB_PASSWORD is required}"
: "${SPRING_FLYWAY_USER:?SPRING_FLYWAY_USER is required}"
: "${SPRING_FLYWAY_PASSWORD:?SPRING_FLYWAY_PASSWORD is required}"

# Local Docker initialization uses the container's owner credentials. On a
# server, set PG_ADMIN_URL (and PGPASSWORD if needed) to a PostgreSQL admin.
PG_ADMIN_URL="${PG_ADMIN_URL:-postgresql://${POSTGRES_USER:-postgres}@localhost:5432/${POSTGRES_DB:-postgres}}"
export PGPASSWORD="${PGPASSWORD:-${POSTGRES_PASSWORD:-}}"

run_psql() {
    psql "$PG_ADMIN_URL" -v ON_ERROR_STOP=1 "$@"
}

run_psql \
    -v owner_user="$SPRING_FLYWAY_USER" \
    -v owner_password="$SPRING_FLYWAY_PASSWORD" \
    -v app_user="$DB_USER" \
    -v app_password="$DB_PASSWORD" \
    -v db_name="$DB_NAME" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'owner_user', :'owner_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'owner_user') \gexec

SELECT format('ALTER ROLE %I WITH LOGIN PASSWORD %L', :'owner_user', :'owner_password') \gexec

SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'app_user', :'app_password')
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'app_user') \gexec

SELECT format('ALTER ROLE %I WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD %L',
              :'app_user', :'app_password') \gexec

SELECT format('CREATE DATABASE %I OWNER %I', :'db_name', :'owner_user')
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = :'db_name') \gexec

SELECT format('ALTER DATABASE %I OWNER TO %I', :'db_name', :'owner_user') \gexec
SQL

run_psql \
    -v owner_user="$SPRING_FLYWAY_USER" \
    -v app_user="$DB_USER" \
    -v db_name="$DB_NAME" <<'SQL'
\connect :"db_name"
ALTER SCHEMA public OWNER TO :"owner_user";
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT CONNECT ON DATABASE :"db_name" TO :"app_user";
GRANT USAGE ON SCHEMA public TO :"app_user";
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO :"app_user";
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO :"app_user";
ALTER DEFAULT PRIVILEGES FOR ROLE :"owner_user" IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO :"app_user";
ALTER DEFAULT PRIVILEGES FOR ROLE :"owner_user" IN SCHEMA public
    GRANT USAGE, SELECT ON SEQUENCES TO :"app_user";
SQL
