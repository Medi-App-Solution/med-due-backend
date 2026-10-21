# Medi-App data model

This document defines the normalized PostgreSQL data model for the Medi-App
backend. It is the design reference for the tables implemented in
[`db/schema.sql`](../db/schema.sql).

## Goals

The model stores:

- user accounts used for authentication,
- a shared medication catalog,
- the medications owned by each user together with their disposal date,
- scheduled disposal-date notifications,
- the device tokens used to deliver push notifications.

The design supports the backend user stories for authentication (US-3),
medication creation (US-5), inventory overview (US-6), editing/deleting
medications (US-7) and push notifications (US-8).

## Assumptions

- Users log in with an email address. There is no separate username column.
- A medication is identified internally by a surrogate `id`. The GTIN is an
  optional, unique business key because medications can be added manually
  without a barcode.
- `disposal_date` is the date on which a medication should be disposed of. It
  matches the "Disposal Date" terminology used by the mobile user stories.
- A user may store the same medication multiple times with different disposal
  dates. The combination of user, medication and disposal date is unique.
- Notification content is generated from the linked medication and user entry
  instead of being stored redundantly.
- Authentication token storage/revocation is not part of this data model.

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
| `password_hash` | `VARCHAR(255)` | not null, non-blank | BCrypt/Argon2-compatible password hash. Plaintext passwords are never stored. |
| `created_at` | `TIMESTAMPTZ` | not null, default `now()` | Creation timestamp. |
| `updated_at` | `TIMESTAMPTZ` | not null, default `now()` | Last update timestamp, maintained by trigger. |

Indexes:

- `users_email_lower_unique_idx` — unique on `lower(email)`.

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
| `last_used_at` | `TIMESTAMPTZ` | not null, default `now()` | Last successful use of the token. |

Indexes:

- `device_tokens_token_unique` — unique token constraint.
- `device_tokens_user_id_idx` — supports loading all devices for a user.

A user can register multiple devices. When a token is re-registered for another
user, the application should update `user_id` and `last_used_at` instead of
creating a duplicate row.

## Relationships

| Relationship | Cardinality | Implementation |
| --- | --- | --- |
| user → inventory entries | 1:n | `medication_user.user_id → users.id` |
| medication → inventory entries | 1:n | `medication_user.medication_id → medications.id` |
| user ↔ medication | n:m | resolved by `medication_user` |
| inventory entry → notifications | 1:n | `notifications.medication_user_id → medication_user.id` |
| user → device tokens | 1:n | `device_tokens.user_id → users.id` |

## Normalization

The model is in third normal form:

- Every table has a primary key.
- Non-key attributes depend on the key, the whole key and nothing but the key.
- Medication name, manufacturer and active ingredient exist only in
  `medications`; `medication_user` references them through `medication_id`.
- `medication_user` stores only attributes of the user-medication relationship:
  disposal date and comments.
- Notifications depend on a `medication_user` entry; user and medication are not
  repeated there.
- A user's devices and their tokens are stored in a separate table because they
  have no dependency on a medication entry.

## Delete behavior

| Operation | Effect |
| --- | --- |
| Delete a user | Cascades to that user's `medication_user` entries and `device_tokens`; the entries cascade to their `notifications`. |
| Delete a medication | Rejected while any `medication_user` entry references it. |
| Delete a `medication_user` entry | Cascades to its `notifications`. |
| Delete a device token | No other rows are affected. |

Medication deletion is restricted so inventory history cannot silently lose its
catalog reference. If catalog cleanup is required, delete unreferenced
medications or introduce soft deletion later.

## Query patterns

- **Login:** `SELECT ... FROM users WHERE lower(email) = lower(?)`.
- **Barcode lookup:** `SELECT ... FROM medications WHERE gtin = ?`.
- **Inventory overview:**
  `medication_user JOIN medications` filtered by `user_id`, ordered by
  `disposal_date`.
- **Due reminders:** `notifications JOIN medication_user JOIN medications` where
  `status = 'PENDING'` and `scheduled_for <= current_date`.
- **Push delivery:** `device_tokens` filtered by `user_id`.

## Naming compatibility with issues #10 and #13

Issues #10 and #13 refer to the user-medication connection table as `stock`.
This model names that table `medication_user` to make its role explicit. When
implementing issue #10, the tables in `db/schema.sql` are authoritative and the
`stock` name should be replaced by `medication_user`.

## Scope

Issue #7 covers the design of the data model and its initial DDL. The following
remain outside this issue:

- provisioning the PostgreSQL server, database and application role (issue #10),
- inserting seed/test data (issue #10),
- database backups (US-13),
- token revocation/refresh-token persistence for authentication,
- quantity/lot tracking, soft deletion and notification payload storage.
