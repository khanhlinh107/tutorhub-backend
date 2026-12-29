# Database Schema

| Version | File | Content |
|---|---|---|
| V1 | `V1__init.sql` | Baseline table `app_metadata(meta_key PK, meta_value, created_at)` |
| V2 | `V2__accounts_organizations_plans.sql` | `organizations`, `users`, `memberships`, `invitations`, `rooms`, `refresh_tokens`, `auth_tokens`, `audit_events`, `plans` (seeded), `subscriptions` |

Target design for all modules: [docs/design/erd.md](../docs/design/erd.md);
`plans` and `subscriptions` are in [docs/design/plans.md](../docs/design/plans.md).

Rules: UUID primary keys, `org_id` on tenant data with index, money as DECIMAL, never edit an applied migration.
