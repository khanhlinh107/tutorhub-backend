# TutorHub Backend

REST API cho **TutorHub** – nền tảng quản lý lớp học thêm và trung tâm (lớp, lịch, điểm danh, học phí, nhắc phí, module học tập, cổng phụ huynh/học sinh).

Frontend: [tutorhub-frontend](https://github.com/khanhlinh107/tutorhub-frontend)

## Công nghệ

| Thành phần | Phiên bản |
|---|---|
| Java | 21+ (đã kiểm thử với JDK 25) |
| Spring Boot | 4.2.1 (Web MVC, Security, Data JPA, Validation, Actuator) |
| Database | PostgreSQL (thật) · H2 in-memory chế độ PostgreSQL (dev) |
| Migration | Flyway |
| API docs | springdoc-openapi 3.3.1 (Swagger UI) |
| Build | Maven Wrapper (không cần cài Maven) |

## Chạy nhanh trên máy

Yêu cầu duy nhất: **JDK 21 trở lên**. Không cần cài Maven hay PostgreSQL – profile mặc định `dev` dùng H2 trong bộ nhớ.

```bash
git clone https://github.com/khanhlinh107/tutorhub-backend.git
cd tutorhub-backend

# Windows (PowerShell / cmd)
mvnw.cmd spring-boot:run
# macOS / Linux / Git Bash
./mvnw spring-boot:run
```

> Nếu máy có nhiều JDK, trỏ `JAVA_HOME` tới JDK 21+ trước khi chạy, ví dụ PowerShell:
> `$env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot"`

Sau khi thấy log `Started TutorhubBackendApplication`, mở:

| URL | Nội dung |
|---|---|
| http://localhost:8080/api/health | Kiểm tra API → `{"status":"UP",...}` |
| http://localhost:8080/swagger-ui.html | Swagger UI (nút **Authorize** dùng Bearer JWT) |
| http://localhost:8080/v3/api-docs | OpenAPI JSON |
| http://localhost:8080/h2-console | H2 console (JDBC URL `jdbc:h2:mem:tutorhub`, user `sa`, không mật khẩu) |

## Chạy với PostgreSQL

```bash
# tạo database trước: CREATE DATABASE tutorhub; CREATE USER tutorhub WITH PASSWORD '...';
export SPRING_PROFILES_ACTIVE=postgres
export DB_URL=jdbc:postgresql://localhost:5432/tutorhub
export DB_USERNAME=tutorhub
export DB_PASSWORD=your-password
./mvnw spring-boot:run
```

Danh sách biến môi trường xem trong [.env.example](.env.example). Không commit secret thật.

| Profile | Database | Swagger |
|---|---|---|
| `dev` (mặc định) | H2 in-memory | Bật |
| `postgres` | PostgreSQL qua `DB_*` | Bật |
| `prod` | PostgreSQL qua `DB_*` (bắt buộc) | Tắt |

## Kiểm thử & build

```bash
./mvnw test        # chạy toàn bộ test (context, health, OpenAPI, 401 JSON)
./mvnw package     # tạo target/tutorhub-backend-0.0.1-SNAPSHOT.jar
java -jar target/tutorhub-backend-0.0.1-SNAPSHOT.jar
```

## Cấu trúc thư mục

```
src/main/java/com/tutorhub
├── TutorhubBackendApplication.java
├── config/              # SecurityConfig (stateless, CORS, lỗi 401/403 JSON), OpenApiConfig (bearerAuth)
└── common/
    ├── api/             # HealthController  GET /api/health
    └── exception/       # ApiError, GlobalExceptionHandler, NotFoundException
src/main/resources
├── application.yml      # profiles dev / postgres / prod
└── db/migration/        # Flyway: V1__init.sql (baseline)
```

Các module nghiệp vụ (auth, organization, class, schedule, attendance, billing, learning, notification, ...) sẽ được thêm dưới `com.tutorhub.<module>` theo kế hoạch.

## Quy ước

- Lỗi trả về theo dạng chuẩn `ApiError`: `{status, code, message, path, timestamp, errors[]}`.
- Mọi endpoint ngoài `/api/health`, Swagger và H2 console đều yêu cầu xác thực (JWT sẽ thêm ở task Auth).
- Schema chỉ thay đổi qua migration Flyway mới (`V2__...sql`, ...); `ddl-auto=validate`.
- Branch: `main` (ổn định), `dev` (tích hợp), `feature/Txx-...` cho từng task.
