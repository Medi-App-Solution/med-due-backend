# Medi-App data model

This document defines the normalized PostgreSQL data model for the Medi-App
backend. It is the design reference for the Flyway migration in
[`V1__initial_schema.sql`](../src/main/resources/db/migration/V1__initial_schema.sql).


## Naming conventions

- Tables and columns use lowercase `snake_case`.
- Table names are plural except for the explicit user-medication connection
  table `medication_user`, which is named after its role.
- Primary keys are `BIGINT` identity columns.
- Audit timestamps use `TIMESTAMPTZ`; business dates use `DATE`.
- Foreign-key columns use the referenced table's singular name plus `_id`
  (for example, `medication_id`).
- `updated_at` columns are maintained by the `set_updated_at` database trigger.

## ER diagram

```mermaid
erDiagram
    USERS ||--o{ MEDICATION_USER : owns
    USERS ||--o{ DEVICE_TOKENS : registers
    MEDICATIONS ||--o{ MEDICATION_USER : "is stored as"
    MEDICATION_USER ||--o{ NOTIFICATIONS : triggers

    USERS {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar google_subject UK
        timestamptz created_at
        timestamptz updated_at
    }

    MEDICATIONS {
        bigint id PK
        varchar gtin UK
        varchar name
        varchar manufacturer
        varchar active_ingredient
        timestamptz created_at
        timestamptz updated_at
    }

    MEDICATION_USER {
        bigint id PK
        bigint user_id FK
        bigint medication_id FK
        date disposal_date
        text comments
        timestamptz created_at
        timestamptz updated_at
    }

    NOTIFICATIONS {
        bigint id PK
        bigint medication_user_id FK
        varchar type
        date scheduled_for
        varchar status
        timestamptz claimed_at
        timestamptz sent_at
        timestamptz created_at
    }

    DEVICE_TOKENS {
        bigint id PK
        bigint user_id FK
        varchar token UK
        varchar platform
        timestamptz created_at
        timestamptz last_used_at
    }
```

## Tables

### `users`

Stores the credentials and identity of an application user. The email address is
the login identifier and is unique regardless of letter case.

| Column | Type | Constraints | Description |
| --- | --- | --- | --- |
| `id` | `BIGINT` | primary key, identity | Surrogate user ID. |
| `email` | `VARCHAR(254)` | not null, non-blank | Login identifier. Unique through a case-insensitive index. |
| `password_hash` | `VARCHAR(255)` | non-blank when present | BCrypt password hash for email and password sign-in. |
| `google_subject` | `VARCHAR(255)` | unique, non-blank when present | Google account identifier (`sub`). |
| `created_at` | `TIMESTAMPTZ` | not null, default `now()` | Creation timestamp. |
| `updated_at` | `TIMESTAMPTZ` | not null, default `now()` | Last update timestamp, maintained by trigger. |

Indexes:

- `users_email_lower_unique_idx` — unique on `lower(email)`.

Each account must have a password hash or a Google account identifier.

### `medications`

Shared catalog of medication master data. Medication attributes are stored only
here, never duplicated in user-specific tables.

| Column | Type | Constraints | Description |
| --- | --- | --- | --- |
| `id` | `BIGINT` | primary key, identity | Surrogate medication ID. |
| `gtin` | `VARCHAR(14)` | nullable, unique when present, format check | GTIN/EAN barcode as a digit string. Manual entries may leave it empty. |
| `name` | `VARCHAR(255)` | not null, non-blank | Medication name. |
| `manufacturer` | `VARCHAR(255)` | nullable | Manufacturer, when known. |
| `active_ingredient` | `VARCHAR(255)` | nullable | Active ingredient, when known. |
| `created_at` | `TIMESTAMPTZ` | not null, default `now()` | Creation timestamp. |
| `updated_at` | `TIMESTAMPTZ` | not null, default `now()` | Last update timestamp, maintained by trigger. |

Constraints and indexes:

- `medications_gtin_format` — allows `NULL` or 8, 12, 13 or 14 digits.
- `medications_gtin_unique_idx` — partial unique index on `gtin` where it is not
  `NULL`.
- `medications_name_lower_idx` — supports case-insensitive name searches.

GTIN values are stored as text so leading zeros are preserved. The join table
stores `medication_id`, not the GTIN; the GTIN is obtained by joining
`medications`. This avoids storing the same GTIN in two tables and keeps manual
medications without a GTIN possible.

### `medication_user`

Connects a user to a medication in the catalog and stores the user-specific
inventory data for that medication. It resolves the many-to-many relationship
between users and medications.

| Column | Type | Constraints | Description |
| --- | --- | --- | --- |
| `id` | `BIGINT` | primary key, identity | Surrogate inventory-entry ID. |
| `user_id` | `BIGINT` | not null, FK → `users.id`, cascade delete | Owner of the entry. |
| `medication_id` | `BIGINT` | not null, FK → `medications.id`, restrict delete | Referenced catalog medication. |
| `disposal_date` | `DATE` | not null | Date on which this entry should be disposed of. |
| `comments` | `TEXT` | nullable | Optional user comments for this entry. |
| `created_at` | `TIMESTAMPTZ` | not null, default `now()` | Creation timestamp. |
| `updated_at` | `TIMESTAMPTZ` | not null, default `now()` | Last update timestamp, maintained by trigger. |

Constraints and indexes:

- `medication_user_unique_entry` — unique on
  `(user_id, medication_id, disposal_date)`.
- `medication_user_user_disposal_idx` — supports listing and sorting a user's
  inventory by disposal date.
- `medication_user_medication_idx` — supports lookups by medication.

Multiple users can reference the same medication. A user can reference the same
medication multiple times when the disposal dates differ.

### `notifications`

Stores scheduled disposal reminders for an inventory entry.

| Column | Type | Constraints | Description |
| --- | --- | --- | --- |
| `id` | `BIGINT` | primary key, identity | Surrogate notification ID. |
| `medication_user_id` | `BIGINT` | not null, FK → `medication_user.id`, cascade delete | Inventory entry that triggers the reminder. |
| `type` | `VARCHAR(32)` | not null, non-blank, default `DISPOSAL_REMINDER` | Notification type. |
| `scheduled_for` | `DATE` | not null | Date on which the notification becomes due. |
| `status` | `VARCHAR(16)` | not null, default `PENDING`, check constraint | `PENDING`, `SENT`, `FAILED` or `CANCELLED`. |
| `claimed_at` | `TIMESTAMPTZ` | nullable | Set while an instance is sending the reminder. |
| `sent_at` | `TIMESTAMPTZ` | nullable | Time at which the notification was sent. |
| `created_at` | `TIMESTAMPTZ` | not null, default `now()` | Creation timestamp. |

Constraints and indexes:

- `notifications_status_check` — restricts the status values.
- `notifications_unique_schedule` — unique on
  `(medication_user_id, type, scheduled_for)` to prevent duplicate reminders.
- `notifications_due_idx` — supports the daily scheduler query by status and
  due date.
- `notifications_unique_schedule` also provides the index used for lookups by
  inventory entry.

The daily job writes these rows. It claims a row by setting `claimed_at`, sends
the push outside of any transaction, then stores the status and clears the claim.
A claim older than 30 minutes belongs to a crashed run and can be taken over.

- `PENDING` — not sent yet, or the user has no registered device.
- `SENT` — at least one device got the reminder. Never sent again.
- `FAILED` — no device got it. Retried while the date is in the catch-up window.
- `CANCELLED` — the entry got another date during the run, or no device was
  registered before the window closed. Sent after all if the entry is due again.

`notifications` deliberately has no `user_id` or `medication_id`. Both are
available through `medication_user`, so storing them again would duplicate data.

### `device_tokens`

Stores push-notification device tokens registered by a user.

| Column | Type | Constraints | Description |
| --- | --- | --- | --- |
| `id` | `BIGINT` | primary key, identity | Surrogate device-token ID. |
| `user_id` | `BIGINT` | not null, FK → `users.id`, cascade delete | Owner of the device token. |
| `token` | `VARCHAR(512)` | not null, non-blank, unique | FCM registration token. |
| `platform` | `VARCHAR(16)` | not null, check constraint | `ANDROID`, `IOS` or `WEB`. |
| `created_at` | `TIMESTAMPTZ` | not null, default `now()` | Registration timestamp. |
| `last_used_at` | `TIMESTAMPTZ` | not null, default `now()` | Last registration of, or successful push to, the token. |

Indexes:

- `device_tokens_token_unique` — unique token constraint.
- `device_tokens_user_id_idx` — supports loading all devices for a user.

A user can register multiple devices. When a token is re-registered for another
user, the application updates `user_id` and `last_used_at` instead of creating a
duplicate row. Tokens that FCM reports as unregistered are deleted.

## Relationships

| Relationship | Cardinality | Implementation |
| --- | --- | --- |
| user → inventory entries | 1:n | `medication_user.user_id → users.id` |
| medication → inventory entries | 1:n | `medication_user.medication_id → medications.id` |
| user ↔ medication | n:m | resolved by `medication_user` |
| inventory entry → notifications | 1:n | `notifications.medication_user_id → medication_user.id` |
| user → device tokens | 1:n | `device_tokens.user_id → users.id` |
- token revocation/refresh-token persistence for authentication,
- quantity/lot tracking, soft deletion and notification payload storage.
