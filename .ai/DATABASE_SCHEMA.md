# Database Schema

| Version | File | Content |
|---|---|---|
| V1 | `V1__init.sql` | Baseline table `app_metadata(meta_key PK, meta_value, created_at)` |

Domain tables (users, organizations, memberships, invitations, students, guardians, classes, ...) start at V2 (T03).
Rules: UUID primary keys, `org_id` on tenant data with index, money as DECIMAL, never edit an applied migration.
