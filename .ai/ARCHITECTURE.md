# Architecture – Backend

- Modular monolith, Spring Boot 4.2 (Java 21 target), REST/JSON, stateless.
- Packages: `com.tutorhub.config` (security, OpenAPI), `com.tutorhub.common` (health, errors);
  feature modules will live in `com.tutorhub.<module>` with `controller / service / repository / dto / entity`.
- Security: Spring Security, stateless session, CSRF off (token API), CORS from `app.cors.allowed-origins`.
  Unauthenticated → 401 `ApiError` JSON; forbidden → 403. JWT filter arrives with the auth task (T07).
- Errors: `GlobalExceptionHandler` maps exceptions to `ApiError {status, code, message, path, timestamp, errors}`.
- Persistence: JPA with `ddl-auto=validate`; schema owned by Flyway. Profiles: `dev` (H2, PostgreSQL mode),
  `postgres`, `prod` (Swagger disabled).
- Docs: springdoc-openapi, Swagger UI at `/swagger-ui.html`, `bearerAuth` security scheme.
