# medi-app-backend

Backend for the medi-app mobile frontend.

A Spring Boot REST API that serves the [medi-app-mobile](https://github.com/Medi-App-Solution/med-due-mobile) Flutter application.

## Versions used

- Java 25
- Spring Boot 4.1.1
- Spring Modulith 2.1.1
- Spring Data JPA with Flyway (versions managed by Spring Boot)
- PostgreSQL 18.6
- Maven 3.9.16 (via Maven Wrapper)

## Architecture

The backend follows a modular monolith architecture built with
[Spring Modulith](https://spring.io/projects/spring-modulith). Each business
capability lives in its own module with a well-defined boundary, while all
modules are still built and deployed as a single application.

```
┌──────────────────────────────────────────────────────────────┐
│  status      application info endpoint (/api/v1/info)        │
├──────────────────────────────────────────────────────────────┤
│  auth        registration, login, logout, JWTs (/api/auth)   │
├──────────────────────────────────────────────────────────────┤
│  inventory   medication entries (/api/v1/medications)        │
├──────────────────────────────────────────────────────────────┤
│  barcode     scanned barcode lookup (/api/v1/barcodes)       │
├──────────────────────────────────────────────────────────────┤
│  notification  push device tokens (/api/v1/device-tokens)    │
│              and the daily disposal reminder                 │
├──────────────────────────────────────────────────────────────┤
│  shared      cross-cutting infrastructure (OPEN module)      │
│              e.g. global exception handling                  │
└──────────────────────────────────────────────────────────────┘
```

### Package structure

```
src/main/java/com/medapp/backend
├── MedDueBackendApplication.java   # Application entry point
├── auth/                           # Registration, login, logout, JWT security
├── barcode/                        # Barcode decoding and lookup
├── inventory/                      # Medication entries and catalog
├── notification/                   # Device tokens, daily reminder job, FCM
├── status/                         # Application info endpoint
└── shared/                         # Shared module (cross-cutting)
    ├── package-info.java           # @ApplicationModule(type = OPEN)
    ├── exception/                  # Global exception handling
    └── info/                       # Actuator build info
```

### Design decisions

- **Package by feature**: each module (for example `inventory`) encapsulates its own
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
[`docs/data-model.md`](docs/data-model.md) and implemented as a Flyway
migration in
[`src/main/resources/db/migration/V1__initial_schema.sql`](src/main/resources/db/migration/V1__initial_schema.sql).

| Table | Purpose |
| --- | --- |
| `users` | User accounts with a password hash or a Google account ID. |
| `medications` | Official medication catalog, one row per GTIN. Only the Swissmedic import writes it. |
| `medication_user` | A user's medication entry with its own name, disposal date and comments, and an optional link to the catalog. |
| `notifications` | Scheduled disposal-date reminders for a user's medication entry. |
| `device_tokens` | Push-notification tokens registered by users. |
| `revoked_tokens` | IDs of access tokens revoked by logout, kept until the token has expired. |

The connection table is named `medication_user` (the `stock` table mentioned in
issue #10). Flyway owns the schema; Hibernate only validates JPA mappings.
Database roles, local Docker usage and the migration workflow are documented in
[`docs/database-setup.md`](docs/database-setup.md).

## Local setup

See [`docs/Dev-Setup.md`](docs/Dev-Setup.md) for the complete, reproducible
setup guide from a fresh clone to a running application.

### Prerequisites

- JDK 25
- Docker with Docker Compose for the local PostgreSQL database

### Start the database

```bash
cp .env.example .env
# Edit .env and replace the placeholder passwords and JWT_SECRET.
docker compose up -d
```

`./scripts/setup-env.sh` creates the same file with generated secrets.

### Run locally

Start the application from the project root:

```bash
./mvnw spring-boot:run
```

Spring Boot imports `.env` automatically; Docker Compose reads the same file.
Flyway applies pending migrations on startup. The application connects to the
local database as `med_due_app`; migrations run as `med_due_owner`.

Optionally load development data. Load `.env` into the shell first, because
`psql` does not read it:

```bash
set -a
. ./.env
set +a

PGPASSWORD="$DB_PASSWORD" psql \
  -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" \
  -v ON_ERROR_STOP=1 -f db/seed.sql
```

The application starts on `http://localhost:8080`.

### Verify

- Health endpoint: `http://localhost:8080/actuator/health`
- Actuator info endpoint: `http://localhost:8080/actuator/info`
- Application info endpoint: `http://localhost:8080/api/v1/info`

### Swagger UI

Set `SWAGGER_ENABLED=true` in `.env` (already set in `.env.example`), restart the
application and open `http://localhost:8080/swagger-ui.html`.

To call protected endpoints, run `POST /api/auth/login`, copy the `accessToken`
and paste it under **Authorize**, without `Bearer`. The OpenAPI description is at
`/v3/api-docs`. Both are off by default; keep them off on a server.

### Build

```bash
./mvnw clean package
```

The runnable JAR is generated at `target/med-due-backend-0.0.1-SNAPSHOT.jar`.

The PostgreSQL migration tests use Testcontainers and are skipped automatically
when Docker is not available. They run in CI, where Docker is present.

### Build the Docker image locally

```bash
docker build -t med-due-backend:local .
docker run --rm -p 8080:8080 --env-file .env med-due-backend:local
```

The container needs a reachable PostgreSQL instance; adjust `DB_HOST` in the
environment when the database is not on the container's localhost.

## Tests

```bash
./mvnw verify            # both
./mvnw verify -DskipITs  # unit
./mvnw verify -DskipUTs  # integration
```

## Automation

`Makefile` wraps the recurring local tasks:

```bash
make help        # list targets
make env         # create .env with generated passwords
make lint        # Spotless and Checkstyle
make test        # unit and integration tests
make build       # runnable JAR
make docker-build
make ci          # local equivalent of the CI pipeline
```

`scripts/setup-env.sh` creates `.env` from `.env.example` and refuses empty or
placeholder values. The runtime variables are documented in
[`docs/database-setup.md`](docs/database-setup.md); targets, build variables and
the release trigger are documented in
[`docs/automation.md`](docs/automation.md).

## Code style

Formatting is checked with Spotless (palantir-java-format), code rules with
Checkstyle. Run both before you push:

```bash
./mvnw spotless:apply checkstyle:check
```

The `lint.yml` workflow runs the same checks on pull requests, on `main` and
weekly. Details: [`docs/code-guidelines.md`](docs/code-guidelines.md).

## CI/CD build pipeline

- `pr-gate.yml`: tests release scripts, warms the Maven cache and runs unit
  and integration tests in parallel for pull requests to `main`.
- `main.yml`: resolves the version and commit before building, runs tests,
  packages and verifies the JAR, then builds the container. Pushes to
  `feature/**` create a minor release; pushes to `fix/**` or `bugfix/**` create a patch
  release. A manual run with an existing `vMAJOR.0.0` tag creates the next
  major release from that exact tagged commit. Tag pushes alone do not run it.
- Pushes to `main` run checks and builds, without publishing another release
  or pushing an image. File artifacts remain available in Actions for 14 days.
- Releases use the same version for the embedded application version, JAR,
  GitHub Release and image at `ghcr.io/medi-app-solution/med-due-backend`.

Repository variables `JAVA_VERSION` and `JAVA_DISTRIBUTION` set the JDK.

Documentation (German):

- [Test and build pipeline](docs/testing-pipeline.md)
- [Artifact management, version rules and manual major releases](docs/artifact-management.md)
- [Source and artifact management in the team](docs/team-development.md)

## Configuration

Configuration lives in `src/main/resources/application.yml`. Database settings
are read from `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER` and `DB_PASSWORD`;
Flyway uses the separate `SPRING_FLYWAY_USER` and `SPRING_FLYWAY_PASSWORD`.
Sensitive values must be provided via environment variables and never committed
to the repository. See [`docs/database-setup.md`](docs/database-setup.md) for
the full database setup.

JWT settings are read from `JWT_SECRET` (required, HMAC-SHA256 key with at
least 32 bytes, e.g. `openssl rand -base64 48`) and `JWT_EXPIRATION` (token
lifetime, default `1h`).

## Authentication

The `auth` module issues stateless JWT access tokens (HS256) and validates them
with Spring Security's OAuth2 resource server (signature, expiry, issuer and
revocation).
Passwords are stored as BCrypt hashes in `users.password_hash`; emails are
normalized to lowercase.

| Method | Endpoint | Auth | Description |
| --- | --- | --- | --- |
| `POST` | `/api/auth/register` | public | Creates a user (`{"email", "password"}`, password 8–72 characters and max. 72 bytes) and returns a token. `409` if the email exists. |
| `POST` | `/api/auth/login` | public | Returns a token for valid credentials, otherwise `401`. |
| `POST` | `/api/auth/google` | public | Exchanges a Google ID token (`{"idToken": "…"}`) for a MedDue token. Creates the account on first sign-in and returns `200`. Returns `401` for invalid tokens, `409` for an existing email on another account and `503` if Google sign-in is unavailable. |
| `POST` | `/api/auth/logout` | Bearer | Revokes the token used for the request and returns `204`. That token then gets `401` everywhere, including a second logout. Other tokens of the user stay valid. |
| `GET` | `/api/auth/me` | Bearer | Returns `id` and `email` of the authenticated user. |

Token response:

```json
{ "accessToken": "<jwt>", "tokenType": "Bearer", "expiresIn": 3600 }
```

Send the token as `Authorization: Bearer <jwt>`. The token subject (`sub`) is
the user id. Apart from the three public auth endpoints, `/api/v1/info`, `/actuator/health` and
`/actuator/info`, all endpoints require a valid token. After loading
`db/seed.sql`, the demo user `demo@med-due.local` / `demo-password` can log in.

Set `GOOGLE_WEB_CLIENT_ID` to the OAuth Web Client ID that the Flutter app passes
as `serverClientId`. The client sends `account.authentication.idToken` to
`POST /api/auth/google` over HTTPS and uses the returned `accessToken` for
`GET /api/auth/me` and other protected endpoints. The server identifies returning
Google users by Google's `sub` claim. Existing accounts with the same email
address require their original sign-in method.

### Logout

Every token has a unique ID (`jti`). Logout stores this ID and the expiry in
`revoked_tokens`, never the token itself, and every authenticated request checks
it. Each logout also deletes IDs whose token expired more than 60 seconds ago,
the clock skew that token validation tolerates.

Tokens without a `jti` were issued before logout existed. They cannot be revoked
and are rejected with `401`, so users have to sign in once after this version is
deployed.

## Medication entries

The `inventory` module manages the medications of the authenticated user. All
endpoints require a Bearer token and only see the user's own entries.

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/v1/medications` | Lists all entries. `sort` is `disposalDate` (default) or `name` (case-insensitive), `direction` is `asc` (default) or `desc`. |
| `POST` | `/api/v1/medications` | Creates an entry and returns `201`. |
| `PUT` | `/api/v1/medications/{id}` | Replaces name, disposal date and comments. Changes the catalog link only if `gtin` is sent. |
| `DELETE` | `/api/v1/medications/{id}` | Deletes the entry and returns `204`. The client asks the user for confirmation first. |

Request body (responses also contain `id`):

```json
{ "name": "Vitamin D3", "disposalDate": "2027-12-31", "comments": "Kitchen", "gtin": null }
```

- `name`: required, not blank, at most 255 characters.
- `disposalDate`: required, `YYYY-MM-DD`, year 1900 to 9999. Past dates are allowed.
- `comments`: optional, at most 2000 characters.
- `gtin`: optional, 8, 12, 13 or 14 digits. Send the `gtin` from the barcode lookup to
  link the entry to the catalog. The response contains it with 14 digits, or `null` if
  the catalog does not know it.

A missing entry and an entry of another user return the same `404`. Invalid
input returns `400`, and `message` names each invalid field:

```json
{
  "timestamp": "2026-12-17T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "disposalDate: must not be null, name: must not be blank"
}
```

The name belongs to the entry. Creating, renaming or deleting an entry never changes
the catalog.

## Barcode lookup

`POST /api/v1/barcodes/lookup` (Bearer token required) decodes a scanned barcode
and returns the medication name and disposal date. Send the scanner output
unchanged as a JSON string; the group separator is escaped as `\u001d`:

```json
{ "barcode": "]d201076801234567811727033110ABC\u001d21SN42" }
```

```json
{
  "gtin": "07680123456781",
  "name": "Dafalgan 500 mg",
  "disposalDate": "2027-03-31",
  "batch": "ABC",
  "serial": "SN42"
}
```

- Supported:
  - GS1 element strings (DataMatrix, GS1-128, QR Code, DataBar), with or without
    symbology identifier and in the printed form `(01)…(17)…`. The square code on
    most medicine packages is a GS1 DataMatrix.
  - QR codes with a GS1 Digital Link, for example
    `https://id.gs1.org/01/07680123456781/10/ABC/21/SN42?17=270331`, on any domain.
    The server only reads the link and never opens it.
  - Plain EAN-8, UPC-A, EAN-13 and GTIN-14 numbers.
- Not supported: UPC-E and compressed GS1 Digital Links.
- QR codes that only link to the leaflet, for example on swissmedicinfo.ch, contain
  no medicine data. They return `400` with a message to scan the other code.
- `gtin` always has 14 digits. Values that cannot be resolved are `null`. Plain
  EAN/UPC numbers contain no date.
- `disposalDate` is the expiry date (AI 17, otherwise AI 7003 without the time). Day `00` means the last day of the
  month.
- `name` comes from the `medications` catalog, which is filled daily with the
  medicines authorised in Switzerland. See
  [`docs/medication-catalog.md`](docs/medication-catalog.md).

| Status | Meaning |
| --- | --- |
| `200` | Name, disposal date or both were resolved. |
| `400` | The barcode is malformed, has a wrong check digit, an invalid date or neither GTIN nor expiry date, or is longer than 2048 characters. |
| `401` | The token is missing or invalid. |
| `404` | The GTIN is valid but not in the catalog, and the barcode contains no date. |

Errors contain a readable `message`.

## Push notifications

The `notification` module stores the devices of a user and sends a push message
when a medication entry reaches its disposal date.

| Method | Endpoint | Auth | Description |
| --- | --- | --- | --- |
| `PUT` | `/api/v1/device-tokens` | Bearer | Registers an FCM token (`{"token": "…", "platform": "ANDROID"}`, also `IOS` or `WEB`) and returns `{"id", "platform"}`. Repeating the call is safe. A token of another user moves to the caller. |
| `DELETE` | `/api/v1/device-tokens/{id}` | Bearer | Removes a token of the caller with `204`, otherwise `404`. |

The app registers its token after every login and whenever FCM issues a new one.
It keeps the returned `id` and calls `DELETE` before `POST /api/auth/logout`,
which revokes the access token.

The job runs daily at 08:00 in `Europe/Zurich`:

- It also covers disposal dates of the last 3 days, so a downtime or a failed
  delivery is made up for by the next run.
- It is safe to run more often or on several instances. With
  `PUSH_CRON="0 0 8-20 * * *"`, failed reminders are retried within the hour
  instead of on the next day.
- A reminder counts as sent when at least one device got it. It goes to the 20
  most recently used devices of the user.
- Without a device, the reminder stays `PENDING` and is sent if a device is
  registered in time. After the 3 days it becomes `CANCELLED`.
- If the server crashes after FCM accepted a message but before this is stored,
  the reminder is sent again. It then replaces the first one on the device.
- The text is neutral, because lock screens and Google can see it. The data
  payload has `type` (`DISPOSAL_REMINDER`) and `entryId`, so the app can open the
  entry.

Push needs a Firebase project: set `FCM_PROJECT_ID`, and `FCM_CREDENTIALS_FILE`
to a service account key with the Firebase Cloud Messaging API role. Without
a file, Application Default Credentials are used. Without credentials the
application starts normally, logs that push is disabled, and sends nothing. All
variables are listed in [`docs/automation.md`](docs/automation.md).
