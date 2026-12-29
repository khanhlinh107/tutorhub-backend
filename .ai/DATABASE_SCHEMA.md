# Database Schema

| Version | File | Content |
|---|---|---|
| V1 | `V1__init.sql` | Baseline table `app_metadata(meta_key PK, meta_value, created_at)` |
| V2 | `V2__accounts_organizations_plans.sql` | `organizations`, `users`, `memberships`, `invitations`, `rooms`, `refresh_tokens`, `auth_tokens`, `audit_events`, `plans` (seeded), `subscriptions` |
| V3 | `V3__students_classes_enrollments.sql` | `students`, `guardians`, `student_guardians`, `classes`, `class_teachers`, `enrollments`; `invitations.student_id`, `guardian_id` |

Target design for all modules: [docs/design/erd.md](../docs/design/erd.md);
`plans` and `subscriptions` are in [docs/design/plans.md](../docs/design/plans.md).

`active_marker` is TRUE for the current row and NULL for history; it backs the "only one current row" constraints.

Rules: UUID primary keys, `org_id` on tenant data with index, money as DECIMAL, never edit an applied migration.
