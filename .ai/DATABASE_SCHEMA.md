# Database Schema

| Version | File | Content |
|---|---|---|
| V1 | `V1__init.sql` | Baseline table `app_metadata(meta_key PK, meta_value, created_at)` |
| V2 | `V2__accounts_organizations_plans.sql` | `organizations`, `users`, `memberships`, `invitations`, `rooms`, `refresh_tokens`, `auth_tokens`, `audit_events`, `plans` (seeded), `subscriptions` |
| V3 | `V3__students_classes_enrollments.sql` | `students`, `guardians`, `student_guardians`, `classes`, `class_teachers`, `enrollments`; `invitations.student_id`, `guardian_id` |
| V4 | `V4__registration_requests.sql` | `registration_requests`; `classes.enrollment_open`, `enrollment_info` |
| V5 | `V5__schedules_sessions.sql` | `schedules`, `class_sessions` |
| V6 | `V6__attendance.sql` | `attendance`; `class_sessions.attendance_version` |
| V7 | `V7__tuition.sql` | `fee_policies`, `invoices`, `invoice_adjustments`, `payments`; `enrollments.discount_type`, `discount_value` |
| V8 | `V8__payment_reconciliation.sql` | `integrations`, `payment_events`, `sandbox_transfers`; `payments.event_id`; `payments.recorded_by` and `audit_events.actor_user_id` may be null when the system acted |
| V9 | `V9__assignments_materials.sql` | `assignments`, `submissions`, `materials`, `files`, `file_contents` |

Target design for all modules: [docs/design/erd.md](../docs/design/erd.md);
`plans` and `subscriptions` are in [docs/design/plans.md](../docs/design/plans.md).

`active_marker` is TRUE for the current row and NULL for history; it backs the "only one current row" constraints. `registration_requests.open_marker` does the same for requests that still wait,
and `invoices.live_marker` for the draft or issued invoice of a month. What is still owed is never stored: it is the total of an
issued invoice minus its confirmed payments. "Handed in late" is not stored either: it is `submitted_at` compared with `due_at`.

A row in `files` belongs to one assignment, submission or material, or to nobody while its form is still open. The content is on
disk under `storage_key`, or in `file_contents` with `APP_FILES_STORE=database`.

Rules: UUID primary keys, `org_id` on tenant data with index, money as DECIMAL, never edit an applied migration.
