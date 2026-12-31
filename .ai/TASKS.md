# Tasks

Full backlog (T01–T58) lives in the project plan Google Sheet ("Task chi tiết" tab).

| ID | Task | Status | Evidence |
|---|---|---|---|
| T01 | Create GitHub repositories and runnable base code (backend + frontend) | Done | Initial commit on `main` |
| T02 | Finalize backlog & architecture docs | Todo | |
| IOC 938 | Data model, permission matrix and tuition design ([docs/design](../docs/design/README.md)) | In review – waiting for mentor approval | `docs/design/` |
| IOC 939 | Accounts, organizations and tenant isolation, FR01–FR03 (T07–T12) | Implemented and tested, waiting for mentor review | `TenantIsolationTests` on H2 and PostgreSQL |
| IOC 940 | Students, guardians, classes and enrollments, FR04–FR05, plus teacher assignment | Implemented and tested, waiting for mentor review | `EnrollmentTests`, `StudentAccessTests` on H2 and PostgreSQL |
| IOC 941 | Online admissions (FR06) and Excel import (FR22, import only; export is not part of this task) | Implemented and tested, waiting for mentor review | `RegistrationTests`, `StudentImportTests` on H2 and PostgreSQL |
| IOC 942 | Timetable and make-up lessons, FR07 | Implemented and tested, screens included | `ScheduleTests` on H2 and PostgreSQL; pictures in `tutorhub-frontend/docs/evidence/sprint4` |
| IOC 943 | Attendance, FR08 | Implemented and tested, screens included | `AttendanceTests` on H2 and PostgreSQL; same pictures |
| IOC 944 | Deployment with HTTPS and mid-term demo (T52) | Prepared and tested in CI. Still open: a hosting account, the public address, and the mentor's feedback | [docs/deploy.md](../docs/deploy.md), [docs/demo-giua-ky.md](../docs/demo-giua-ky.md), [docs/feedback.md](../docs/feedback.md) |
| IOC 945 | Fee policies, monthly invoices and debts, FR09–FR10 (T23–T25) | Implemented and tested, screens included | `TuitionTests`; `InvoiceTests` on H2 and PostgreSQL; pictures in `tutorhub-frontend/docs/evidence/sprint5` |
| IOC 946 | Payments by cash or transfer, receipts and VietQR, FR11 (T26, T28) | Implemented and tested, screens included | `PaymentTests` on H2 and PostgreSQL; `VietQrTests`; same pictures |
| IOC 947 | Payment webhook on a test gateway, matching and different amounts, FR12 (T29, T30) | Implemented and tested, not submitted | `ReconciliationTests` on H2 and PostgreSQL, `InvoiceCodeTests`, `tutorhub-frontend/docs/evidence/sprint6/` |
| IOC 948 | Homework, grading, class materials and the student portal, FR14–FR17 (T36, T37) | Implemented and tested, screens included, not submitted | `AssignmentTests`, `SubmissionTests`, `MaterialTests`, `FileTests` on H2 and PostgreSQL; `tutorhub-frontend/docs/evidence/sprint6/bt-*.png` |
| PLAN | Free / Premium / Business plans ([design](../docs/design/plans.md)) | Activation, teacher, room, class and student limits and the Excel feature check implemented; the rest follows the sprints in the design. Scope change needs mentor approval | `docs/design/plans.md` |
| T03 | Foundation ERD & Flyway migration | Accounts done in V2, students and classes in V3, admissions in V4 | |
