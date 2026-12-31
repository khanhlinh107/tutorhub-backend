# Architecture – Backend

- Modular monolith, Spring Boot 4.2 (Java 21 target), REST/JSON, stateless.
- Packages: `com.tutorhub.config` (security, OpenAPI), `com.tutorhub.common` (health, errors);
  feature modules will live in `com.tutorhub.<module>` with `controller / service / repository / dto / entity`.
- Security: Spring Security, stateless session, CSRF off (token API), CORS from `app.cors.allowed-origins`.
  Unauthenticated → 401 `ApiError` JSON; forbidden → 403.
  `JwtAuthenticationFilter` verifies the 15-minute HS256 token, then `AccessService` reloads user, membership and
  organization on every request, so locking works immediately. `SecurityConfig` lists every path with its roles and
  denies the rest: **a new endpoint must be added there**.
- Object scope: `StudentAccess` decides which students and enrollments a role may read; `ClassService.requireVisible`
  does it for classes. Out of scope answers 404.
- Lock order for capacity, plan limits and history: organization → class → registration request → student → guardian. Keep this order in new
  code to avoid deadlocks, and lock before counting.
- Lessons (`schedule`): a weekly schedule creates its lessons at once, so calendars, attendance and tuition only read
  `class_sessions`. `Timetable` picks and locks the teacher and room, then refuses overlaps. Lock order: class → teacher
  membership → room; `LessonService.lockVisible` locks the class before it loads the lesson.
- Attendance: `Roster` is the only rule for who belongs in a lesson (attendance, make-up lessons, tuition). Every save raises
  `class_sessions.attendance_version`, so an old sheet cannot overwrite a newer one. Corrections are audit events.
- Cross-module reactions run in the same transaction through events: `InvitationAccepted`, `ClassClosed`,
  `EnrollmentPeriodChanged`, `LessonPlanChanged`. A listener that throws refuses the change.
- History: enrollments, guardian links and teacher assignments are ended (`active_marker = NULL`), never deleted.
- Class dates use Vietnam time (`BusinessTime`), not the server's time zone.
- Admissions (`registration`): `PublicRegistrationService` serves anonymous visitors and never reveals who is registered;
  `RegistrationService` is the owner's side and reuses `StudentService`, `GuardianService` and `EnrollmentService`.
- Excel import: `StudentSheet` knows the file layout, `StudentImportService` the rules. The file is parsed before the
  organization is locked. Limits: 1,000 rows, 1 MB, 20 MB unpacked.
- `InvitationAccepted` is handled in the accepting transaction; the student module uses it to connect the account.
- Sessions: 7-day refresh token in an HttpOnly, SameSite=Strict cookie, rotated on every use; only hashes are stored.
- Email: publish an `EmailMessage` event; it is sent in the background after commit. `app.mail.mode` is `log` or `smtp`.
- Rate limits (`RateLimiter`) are in memory, per client IP: fine for one instance. The `prod` profile reads the client IP
  and the scheme from the `X-Forwarded-*` headers, but only when the proxy has a private address.
- Time: truncate to microseconds before storing an `Instant` that is compared with "now" (see `PlanService`).
- Authorization design: [docs/design/permissions.md](../docs/design/permissions.md). Tenant isolation uses
  `org_id` from the JWT, `org_id`-scoped queries and composite foreign keys `(org_id, id)`.
- Subscription plans (teachers, rooms, Excel import, class and student limits are enforced; the rest comes with its features): [docs/design/plans.md](../docs/design/plans.md). Plan checks run on the backend after
  the role check; the plan is read from the database, never from the JWT.
- Tuition (`tuition`), rules in [docs/design/tuition.md](../docs/design/tuition.md): `Tuition` is the formula without a
  database, `ClassMonth` decides which lessons are charged, and `Billing` puts both together with prices and corrections of
  earlier months. The preview and the batch both use `Billing`, so what the owner checked is what gets issued.
  Lock order: organization (invoice and receipt numbers) → classes by id → invoice row.
- Files (`file`): uploaded on their own first, then used by the id in a form, so each file shows its progress and can be tried
  again. `FileType` recognises them by content. `FileService.replace` attaches them to an assignment, submission or material;
  what was never used is deleted at the next upload. `FileStorage` keeps the content on disk or in the database and follows the
  transaction: nothing stays after a rollback.
- Homework and materials (`learning`): `AssignmentService` and `GradingService` are the side of the class, `HomeworkService` that
  of the student and the parents, `FileAccess` decides who opens a file. An assignment is for the students who are in the class
  on the day of its deadline. Lock order: class (when creating) → assignment; every change of an assignment, its work and its
  grades locks the assignment row first.
- Bank transfers (`tuition`, `integration`): `PaymentGateway` is the adapter of a payment service. It checks the signature and
  returns a `BankTransfer`; nothing else knows the format of a gateway. `SandboxGateway` is the only one so far.
  `ReconciliationService.receive` stores a transfer once and records it by itself only when it names exactly one issued
  invoice, pays exactly what is owed and was not recorded by hand already. Everything else waits for the owner.
  Lock order: organization → invoice row.
- `ServerKeys` derives keys from `APP_JWT_SECRET` per purpose, so the key of the test gateway is neither stored nor shown.
  A real gateway has its own secret, which must be stored encrypted.
- Payments: what is owed is always computed as total minus confirmed payments; `payments.remaining_after` only repeats a
  receipt as it was printed. `VietQr` builds the QR text; the browser draws it.
- Errors: `GlobalExceptionHandler` maps exceptions to `ApiError {status, code, message, path, timestamp, errors}`.
- Persistence: JPA with `ddl-auto=validate`; schema owned by Flyway. Profiles: `dev` (H2, PostgreSQL mode),
  `postgres`, `prod` (Swagger disabled).
- Deployment ([docs/deploy.md](../docs/deploy.md)): one image with the website and the API on one address, so there is no
  CORS in production. `WebsiteConfig` serves `APP_WEB_DIR` and answers unknown addresses outside `/api` with the start page.
  `FRONTEND_REF` in the `Dockerfile` pins the matching frontend commit: **raise it whenever the API and the website change
  together**. The branch `staging` is what runs on the demo server; it only moves to commits that passed CI.
- Health: `/actuator/health/readiness` is only 200 when start-up, including the sample center, has finished.
- Sample data: `DemoData` fills a sample center through the services. Extend it with every feature that needs data to try.
- Docs: springdoc-openapi, Swagger UI at `/swagger-ui.html`, `bearerAuth` security scheme.
