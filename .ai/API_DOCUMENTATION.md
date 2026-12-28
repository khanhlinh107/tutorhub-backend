# API Documentation

Live contract: `/v3/api-docs` (Swagger UI `/swagger-ui.html`). Full planned list (API001–API115) is in the
project plan sheet, tab "API & Swagger".

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/api/health` | Public | Liveness: `{status, service, timestamp}` |
| GET | `/actuator/health` | Public | Spring Actuator health |
