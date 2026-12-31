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
| IOC 942 | Timetable and make-up lessons, FR07 | Backend implemented and tested | `ScheduleTests` on H2 and PostgreSQL |
| IOC 943 | Attendance, FR08 | Backend implemented and tested | `AttendanceTests` on H2 and PostgreSQL |
| PLAN | Free / Premium / Business plans ([design](../docs/design/plans.md)) | Activation, teacher, room, class and student limits and the Excel feature check implemented; the rest follows the sprints in the design. Scope change needs mentor approval | `docs/design/plans.md` |
| T03 | Foundation ERD & Flyway migration | Accounts done in V2, students and classes in V3, admissions in V4 | |
