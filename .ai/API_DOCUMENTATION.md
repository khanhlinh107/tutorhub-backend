# API Documentation

Live contract: `/v3/api-docs` (Swagger UI `/swagger-ui.html`). Full planned list (API001–API115) is in the
project plan sheet, tab "API & Swagger".

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/api/health`, `/actuator/health` | Public | Liveness |
| POST | `/api/auth/register` | Public | Create OWNER + first organization, send verification email |
| POST | `/api/auth/resend-verification` | Public | Always 202 |
| POST | `/api/auth/verify-email` | Public | `{token}` |
| POST | `/api/auth/login` | Public | Access token in body, refresh token in HttpOnly cookie `tutorhub_refresh` |
| POST | `/api/auth/refresh` | Cookie | Rotate the refresh token |
| POST | `/api/auth/logout` | Cookie | Revoke the session |
| POST | `/api/auth/forgot-password`, `/api/auth/reset-password` | Public | Reset by one-time link; ends all sessions |
| POST | `/api/auth/invitations/preview`, `/api/auth/invitations/accept` | Public | Uses the emailed token |
| POST | `/api/auth/switch-organization` | JWT + cookie | `{membershipId}` |
| GET | `/api/users/me` | JWT | Profile, current organization, plan, memberships |
| GET, PATCH | `/api/organization` | OWNER | Name, model, bank account, plan |
| GET | `/api/teachers` | OWNER, Business center | List teachers |
| PATCH | `/api/teachers/{id}/status` | OWNER, Business center | `ACTIVE` / `LOCKED` |
| GET, POST | `/api/teachers/invitations` | OWNER, Business center | List open / send |
| DELETE | `/api/teachers/invitations/{id}` | OWNER, Business center | Cancel |
| GET, POST | `/api/rooms` | OWNER, Business center | List / create |
| PATCH | `/api/rooms/{id}` | OWNER, Business center | Rename, resize, archive |
| GET | `/api/admin/organizations?page&size` | SUPER_ADMIN | Operational data only |
| POST | `/api/admin/organizations/{id}/subscriptions` | SUPER_ADMIN | `{plan, months, note}` |

Errors use `ApiError`; clients should translate `code`, not `message`. Objects of another organization answer 404.
