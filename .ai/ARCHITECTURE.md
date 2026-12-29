# Architecture – Backend

- Modular monolith, Spring Boot 4.2 (Java 21 target), REST/JSON, stateless.
- Packages: `com.tutorhub.config` (security, OpenAPI), `com.tutorhub.common` (health, errors);
  feature modules will live in `com.tutorhub.<module>` with `controller / service / repository / dto / entity`.
- Security: Spring Security, stateless session, CSRF off (token API), CORS from `app.cors.allowed-origins`.
  Unauthenticated → 401 `ApiError` JSON; forbidden → 403.
  `JwtAuthenticationFilter` verifies the 15-minute HS256 token, then `AccessService` reloads user, membership and
  organization on every request, so locking works immediately. `SecurityConfig` lists every path with its roles and
  denies the rest: **a new endpoint must be added there**.
- Sessions: 7-day refresh token in an HttpOnly, SameSite=Strict cookie, rotated on every use; only hashes are stored.
- Email: publish an `EmailMessage` event; it is sent in the background after commit. `app.mail.mode` is `log` or `smtp`.
- Rate limits (`RateLimiter`) are in memory, per client IP: fine for one instance; behind a proxy the real client IP
  must be forwarded.
- Time: truncate to microseconds before storing an `Instant` that is compared with "now" (see `PlanService`).
- Authorization design: [docs/design/permissions.md](../docs/design/permissions.md). Tenant isolation uses
  `org_id` from the JWT, `org_id`-scoped queries and composite foreign keys `(org_id, id)`.
- Subscription plans (teachers and rooms are enforced; other limits come with their features): [docs/design/plans.md](../docs/design/plans.md). Plan checks run on the backend after
  the role check; the plan is read from the database, never from the JWT.
- Tuition rules (not implemented yet): [docs/design/tuition.md](../docs/design/tuition.md).
- Errors: `GlobalExceptionHandler` maps exceptions to `ApiError {status, code, message, path, timestamp, errors}`.
- Persistence: JPA with `ddl-auto=validate`; schema owned by Flyway. Profiles: `dev` (H2, PostgreSQL mode),
  `postgres`, `prod` (Swagger disabled).
- Docs: springdoc-openapi, Swagger UI at `/swagger-ui.html`, `bearerAuth` security scheme.
