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
  `EnrollmentPeriodChanged`. A listener that throws refuses the change.
- History: enrollments, guardian links and teacher assignments are ended (`active_marker = NULL`), never deleted.
- Class dates use Vietnam time (`BusinessTime`), not the server's time zone.
- Admissions (`registration`): `PublicRegistrationService` serves anonymous visitors and never reveals who is registered;
  `RegistrationService` is the owner's side and reuses `StudentService`, `GuardianService` and `EnrollmentService`.
- Excel import: `StudentSheet` knows the file layout, `StudentImportService` the rules. The file is parsed before the
  organization is locked. Limits: 1,000 rows, 1 MB, 20 MB unpacked.
- `InvitationAccepted` is handled in the accepting transaction; the student module uses it to connect the account.
- Sessions: 7-day refresh token in an HttpOnly, SameSite=Strict cookie, rotated on every use; only hashes are stored.
- Email: publish an `EmailMessage` event; it is sent in the background after commit. `app.mail.mode` is `log` or `smtp`.
- Rate limits (`RateLimiter`) are in memory, per client IP: fine for one instance; behind a proxy the real client IP
  must be forwarded.
- Time: truncate to microseconds before storing an `Instant` that is compared with "now" (see `PlanService`).
- Authorization design: [docs/design/permissions.md](../docs/design/permissions.md). Tenant isolation uses
  `org_id` from the JWT, `org_id`-scoped queries and composite foreign keys `(org_id, id)`.
- Subscription plans (teachers, rooms, Excel import, class and student limits are enforced; the rest comes with its features): [docs/design/plans.md](../docs/design/plans.md). Plan checks run on the backend after
  the role check; the plan is read from the database, never from the JWT.
- Tuition rules (not implemented yet): [docs/design/tuition.md](../docs/design/tuition.md).
- Errors: `GlobalExceptionHandler` maps exceptions to `ApiError {status, code, message, path, timestamp, errors}`.
- Persistence: JPA with `ddl-auto=validate`; schema owned by Flyway. Profiles: `dev` (H2, PostgreSQL mode),
  `postgres`, `prod` (Swagger disabled).
- Docs: springdoc-openapi, Swagger UI at `/swagger-ui.html`, `bearerAuth` security scheme.
