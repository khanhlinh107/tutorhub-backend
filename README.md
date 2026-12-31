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

### Email và tài khoản quản trị khi chạy trên máy

- Email không được gửi thật mà in ra console, bắt đầu bằng `[DEV EMAIL]`. Mở liên kết trong đó để xác minh tài khoản hoặc nhận lời mời.
- Để có tài khoản SUPER_ADMIN, đặt `APP_ADMIN_EMAIL` và `APP_ADMIN_PASSWORD` trước khi chạy.
- Giáo viên và phòng học cần gói Business: đăng nhập SUPER_ADMIN, mở "Các đơn vị" để kích hoạt, rồi chủ đơn vị chọn mô hình Trung tâm.
- Nhập học sinh từ Excel cần gói Premium trở lên. Tuyển sinh trực tuyến có ở mọi gói: mở trang của một lớp, bật "Nhận đăng ký qua mạng" rồi gửi liên kết cho phụ huynh.
- Muốn có sẵn dữ liệu để thử, đặt `APP_DEMO_PASSWORD` trước khi chạy. Ứng dụng tạo một trung tâm mẫu có lớp, lịch, điểm danh, phiếu học phí và khoản thu của tháng trước, bài tập và tài liệu; mọi tài khoản mẫu dùng mật khẩu đó. Danh sách tài khoản ở [docs/demo-giua-ky.md](docs/demo-giua-ky.md).
- Dữ liệu H2 mất khi tắt ứng dụng, kể cả tệp đã tải lên.

## Chạy với PostgreSQL

```bash
# tạo database trước: CREATE DATABASE tutorhub; CREATE USER tutorhub WITH PASSWORD '...';
export SPRING_PROFILES_ACTIVE=postgres
export DB_URL=jdbc:postgresql://localhost:5432/tutorhub
export DB_USERNAME=tutorhub
export DB_PASSWORD=your-password
export APP_JWT_SECRET=$(openssl rand -base64 48)
./mvnw spring-boot:run
```

Tệp tải lên nằm trong thư mục `data/files`, đổi bằng `APP_FILES_DIR`.

Danh sách biến môi trường xem trong [.env.example](.env.example). Không commit secret thật.

| Profile | Database | Swagger |
|---|---|---|
| `dev` (mặc định) | H2 in-memory | Bật |
| `postgres` | PostgreSQL qua `DB_*` | Bật |
| `prod` | PostgreSQL qua `DB_*` (bắt buộc) | Tắt |

## Triển khai

Image Docker chứa cả trang web và API, chạy trên Render hoặc máy chủ riêng, có HTTPS. Xem [docs/deploy.md](docs/deploy.md).

## Kiểm thử & build

```bash
./mvnw test        # chạy toàn bộ test
./mvnw test -DforkCount=2 -DreuseForks=true   # chạy song song, nhanh hơn
./mvnw test -Dtest=TenantIsolationTests,PostgresTenantIsolationTests   # cách ly giữa các đơn vị
./mvnw test -Dtest=EnrollmentTests,PostgresEnrollmentTests            # rút lớp giữ lịch sử, lớp đầy
./mvnw test -Dtest=RegistrationTests,StudentImportTests               # tuyển sinh không trùng, file Excel lỗi báo từng dòng
./mvnw test -Dtest=FileTests,SubmissionTests                          # chỉ người của lớp tải được tệp, nộp muộn, nộp lại
./mvnw package     # tạo target/tutorhub-backend-0.0.1-SNAPSHOT.jar
java -jar target/tutorhub-backend-0.0.1-SNAPSHOT.jar
```

Test cách ly, ghi danh, tuyển sinh, nhập Excel, lịch học, điểm danh, học phí, bài tập, tệp và phân quyền hồ sơ chạy trên cả H2 và PostgreSQL thật. PostgreSQL dùng cho test được tải tự động, không cần cài.

GitHub Actions ([ci.yml](.github/workflows/ci.yml)) chạy toàn bộ test trên Java 21 và 25, quét khóa bí mật trong lịch sử Git, rồi dựng image, chạy bằng Docker Compose với HTTPS, đi hết luồng chính, sao lưu và khôi phục.

## Cấu trúc thư mục

```
src/main/java/com/tutorhub
├── TutorhubBackendApplication.java
├── config/              # SecurityConfig (quyền theo đường dẫn, CORS), WebsiteConfig, JwtAuthenticationFilter, OpenApiConfig
├── common/              # health, lỗi chuẩn, BaseEntity, RateLimiter, CurrentUser
├── auth/                # đăng ký, đăng nhập, phiên, đặt lại mật khẩu
├── organization/        # đơn vị, thành viên, lời mời, AccessService
├── teacher/  room/      # giáo viên, phòng học (Trung tâm)
├── student/             # hồ sơ học sinh, phụ huynh, liên kết, mời tài khoản, nhập Excel
├── studyclass/          # lớp học, phân công giáo viên, ghi danh
├── registration/        # trang tuyển sinh công khai, duyệt đơn đăng ký
├── schedule/            # lịch lặp, buổi học, học bù, điểm danh
├── tuition/             # học phí, phiếu, khoản thu, VietQR, đối soát chuyển khoản
├── integration/         # cổng thanh toán (môi trường thử)
├── file/                # tệp tải lên: kiểm tra loại tệp, lưu trên đĩa hoặc trong database
├── learning/            # bài tập, bài nộp, chấm bài, tài liệu của lớp
├── plan/                # gói cước và quyền theo gói
├── admin/               # SUPER_ADMIN
├── audit/               # nhật ký thao tác
├── demo/                # trung tâm mẫu để demo
└── email/               # gửi email (console hoặc SMTP)
src/main/resources
├── application.yml      # profiles dev / postgres / prod
└── db/migration/        # Flyway: V1 (baseline), V2 (tài khoản, đơn vị, gói cước), V3 (học sinh, lớp, ghi danh), V4 (tuyển sinh), V5 (lịch học), V6 (điểm danh), V7 (học phí), V8 (đối soát), V9 (bài tập, tài liệu, tệp)
```

Các module nghiệp vụ còn lại (điểm kiểm tra, thông báo, báo cáo) sẽ được thêm dưới `com.tutorhub.<module>` theo kế hoạch.

## Quy ước

- Lỗi trả về theo dạng chuẩn `ApiError`: `{status, code, message, path, timestamp, errors[]}`.
- Endpoint nào chưa được khai báo vai trò trong `SecurityConfig` thì bị từ chối.
- Schema chỉ thay đổi qua migration Flyway mới (`V2__...sql`, ...); `ddl-auto=validate`.
- Branch: `main` (ổn định), `dev` (tích hợp), `feature/Txx-...` cho từng task.
