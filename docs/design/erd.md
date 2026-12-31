# ERD và cách ly dữ liệu theo đơn vị

## 1. Quy tắc chung

Nhiều đơn vị dùng chung một database và một schema. Mỗi dòng dữ liệu nghiệp vụ thuộc đúng một đơn vị, xác định bằng `org_id`.

1. **Bảng nghiệp vụ luôn có `org_id NOT NULL`.** Chỉ các bảng ở mục 2 là ngoại lệ.
2. **`org_id` lấy từ JWT đã xác thực**, không nhận từ body, query hay header. Webhook có `orgId` trên URL, nhưng chỉ được chấp nhận khi chữ ký khớp khóa của đúng đơn vị đó.
3. **Mọi truy vấn đều lọc theo `org_id`**, kể cả khi tìm theo `id`: dùng `findByIdAndOrgId`, không dùng `findById`.
4. **Database chặn liên kết chéo đơn vị.** Bảng cha có `UNIQUE (org_id, id)`; bảng con dùng khóa ngoại kép, ví dụ `FOREIGN KEY (org_id, class_id) REFERENCES classes (org_id, id)`. Nhờ vậy, dù code sai cũng không thể ghi danh học sinh của đơn vị A vào lớp của đơn vị B.
5. **Không xóa cứng dữ liệu có lịch sử.** Dùng trạng thái hoặc ngày kết thúc.

Quy ước kiểu dữ liệu: khóa chính là UUID; tiền là `DECIMAL(15,0)` (đồng); thời điểm lưu theo UTC, ngày học và kỳ học phí theo `Asia/Ho_Chi_Minh`. Các bảng đều có `created_at`, bảng sửa được có thêm `updated_at` (không vẽ trong ERD).

Trong sơ đồ, `FK` ở cột trỏ tới bảng nghiệp vụ nghĩa là khóa ngoại kép cùng `org_id`.

## 2. Bảng không bắt buộc `org_id`

| Bảng | Lý do |
|---|---|
| `organizations` | Chính là đơn vị |
| `plans` | Danh mục gói cước dùng chung cho mọi đơn vị |
| `users` | Một người có thể tham gia nhiều đơn vị bằng một tài khoản |
| `refresh_tokens`, `auth_tokens` | Gắn với tài khoản, không gắn với đơn vị |
| `audit_events`, `notifications` | Có `org_id` nhưng được phép NULL, dành cho thao tác và thông báo cấp nền tảng của SUPER_ADMIN |

## 3. Tài khoản và đơn vị (FR01–FR03, FR23, FR24)

```mermaid
erDiagram
    users ||--o{ memberships : "tham gia"
    organizations ||--o{ memberships : "có thành viên"
    organizations ||--o{ invitations : "gửi"
    organizations ||--o{ rooms : "có"
    organizations ||--o{ audit_events : "ghi"
    users ||--o{ refresh_tokens : "phiên"
    users ||--o{ auth_tokens : "mã dùng một lần"
    users ||--o{ audit_events : "thực hiện"

    organizations {
        uuid id PK
        string name
        string slug UK
        string model "SMALL_CLASS, CENTER"
        string status "ACTIVE, LOCKED"
        string bank_bin
        string bank_account_no
        string bank_account_name
    }
    users {
        uuid id PK
        string email UK "lưu chữ thường"
        string password_hash "BCrypt"
        string full_name
        timestamp email_verified_at
        string platform_role "NULL hoặc SUPER_ADMIN"
        string status "PENDING, ACTIVE, LOCKED"
    }
    memberships {
        uuid id PK
        uuid org_id FK
        uuid user_id FK
        string role "OWNER, TEACHER, PARENT, STUDENT"
        string status "ACTIVE, LOCKED"
    }
    invitations {
        uuid id PK
        uuid org_id FK
        string email
        string role "TEACHER, PARENT, STUDENT"
        uuid student_id FK "khi mời học sinh"
        uuid guardian_id FK "khi mời phụ huynh"
        string token_hash UK
        timestamp expires_at
        timestamp accepted_at
        timestamp revoked_at "hủy hoặc bị lời mời mới thay"
    }
    rooms {
        uuid id PK
        uuid org_id FK
        string name
        int capacity
        string status "ACTIVE, ARCHIVED"
    }
    refresh_tokens {
        uuid id PK
        uuid user_id FK
        uuid membership_id FK "đơn vị đang chọn, NULL với SUPER_ADMIN"
        uuid family_id "một lần đăng nhập"
        string token_hash UK
        timestamp expires_at
        timestamp rotated_at "đã đổi lấy token mới"
        timestamp revoked_at
    }
    auth_tokens {
        uuid id PK
        uuid user_id FK
        string purpose "VERIFY_EMAIL, RESET_PASSWORD"
        string token_hash UK
        timestamp expires_at
        timestamp used_at
    }
    audit_events {
        uuid id PK
        uuid org_id FK "NULL với thao tác nền tảng"
        uuid actor_user_id FK
        string action
        string entity_type
        uuid entity_id
        string before_data "JSON, không chứa mật khẩu, khóa"
        string after_data "JSON"
    }
```

- `memberships`: `UNIQUE (org_id, user_id, role)`. Một người có thể vừa là giáo viên vừa là phụ huynh trong cùng đơn vị; mỗi phiên làm việc chỉ dùng một vai trò.
- **Trạng thái:** mục này đã được tạo trong migration `V2`. Hai cột `student_id`, `guardian_id` của `invitations` được thêm trong `V3`. Mã OTP cho phụ huynh sẽ thêm khi làm cổng phụ huynh.
- `refresh_tokens`: mỗi lần làm mới phiên sẽ đổi token. Dùng lại token cũ quá 10 giây bị coi là bị sao chép, và cả phiên đó bị thu hồi.
- SUPER_ADMIN nằm ở `users.platform_role`, không có membership nên không tự động có quyền trong đơn vị nào.
- Lớp nhỏ: chủ đơn vị kiêm giáo viên bằng chính vai trò OWNER, không cần membership TEACHER. Nâng lên Trung tâm cần gói Business và chỉ đổi `model`, không chuyển dữ liệu.
- Hai bảng gói cước `plans` và `subscriptions` nằm ở [plans.md](plans.md).

## 4. Hồ sơ, lớp và tuyển sinh (FR04–FR06)

```mermaid
erDiagram
    users |o--o{ students : "tài khoản"
    users |o--o{ guardians : "tài khoản"
    students ||--o{ student_guardians : "có"
    guardians ||--o{ student_guardians : "giám hộ"
    classes ||--o{ class_teachers : "phân công"
    memberships ||--o{ class_teachers : "dạy"
    classes ||--o{ enrollments : "có"
    students ||--o{ enrollments : "ghi danh"
    classes ||--o{ registration_requests : "nhận"
    registration_requests |o--o| enrollments : "tạo khi duyệt"

    students {
        uuid id PK
        uuid org_id FK
        uuid user_id FK "NULL khi chưa có tài khoản"
        string code
        string full_name
        date date_of_birth
        string status "ACTIVE, ARCHIVED"
    }
    guardians {
        uuid id PK
        uuid org_id FK
        uuid user_id FK "NULL khi chưa có tài khoản"
        string full_name
        string email
        string phone
        string status "ACTIVE, ARCHIVED"
    }
    student_guardians {
        uuid id PK
        uuid org_id FK
        uuid student_id FK
        uuid guardian_id FK
        string relationship
        timestamp confirmed_at "chủ đơn vị duyệt"
        timestamp ended_at "gỡ liên kết, giữ lịch sử"
        boolean active_marker "TRUE hoặc NULL"
    }
    classes {
        uuid id PK
        uuid org_id FK
        string name
        string subject
        int capacity
        string status "DRAFT, ACTIVE, CLOSED"
        boolean enrollment_open "hiện ở trang tuyển sinh"
        string enrollment_info "lịch, học phí ghi cho phụ huynh"
    }
    class_teachers {
        uuid id PK
        uuid org_id FK
        uuid class_id FK
        uuid membership_id FK "OWNER hoặc TEACHER"
        date start_date
        date end_date
        boolean active_marker "TRUE hoặc NULL"
    }
    enrollments {
        uuid id PK
        uuid org_id FK
        uuid class_id FK
        uuid student_id FK
        date start_date "tính cả ngày này"
        date end_date "tính cả ngày này"
        string status "ACTIVE, WITHDRAWN"
        boolean active_marker "TRUE hoặc NULL"
        string discount_type "NONE, PERCENT, AMOUNT"
        decimal discount_value
    }
    registration_requests {
        uuid id PK
        uuid org_id FK
        uuid class_id FK
        uuid enrollment_id FK "có sau khi duyệt"
        string student_name
        string student_key "tên viết thường, bỏ dấu"
        date date_of_birth
        string guardian_name
        string relationship
        string contact_email
        string contact_phone
        string verify_token_hash
        timestamp verify_expires_at
        timestamp contact_verified_at
        string status "UNVERIFIED, PENDING, WAITLISTED, APPROVED, REJECTED"
        boolean open_marker "TRUE khi còn chờ, NULL khi đã xử lý"
        string decision_note
        timestamp decided_at
        uuid decided_by FK
    }
```

- `students`: `UNIQUE (org_id, code)` và `UNIQUE (org_id, user_id)`. `guardians`: `UNIQUE (org_id, user_id)`.
- **Trạng thái:** đã tạo trong migration `V3`; `registration_requests`, `classes.enrollment_open` và `enrollment_info` trong `V4`. Còn lại `enrollments.discount_type`, `discount_value` (làm cùng học phí, FR09).
- `students` và `guardians` có thêm cột `search_text` (chữ thường, bỏ dấu) để tìm "nguyen" ra "Nguyễn".
- `guardians`: cần ít nhất email hoặc số điện thoại; `UNIQUE (org_id, email)`, vì email là tài khoản của phụ huynh.
- **Chống ghi danh trùng:** `UNIQUE (class_id, student_id, active_marker)`. `active_marker` là TRUE khi đang học, NULL khi đã rút. Vì NULL không bị coi là trùng, học sinh có thể rút rồi vào lại mà vẫn giữ các dòng cũ. Cách này chạy được trên cả PostgreSQL và H2 (H2 không hỗ trợ partial unique index). `student_guardians` và `class_teachers` làm tương tự với `(student_id, guardian_id, active_marker)` và `(class_id, membership_id, active_marker)`.
- **Rút lớp:** chỉ ghi `end_date` và đổi trạng thái, không xóa dòng. Vào lại thì tạo dòng mới, và ngày vào phải sau ngày học cuối lần trước để một buổi không bị tính tiền hai lần. Hủy trước ngày vào học thì `end_date` là ngày liền trước `start_date`, nghĩa là không tính buổi nào.
- **Sĩ số:** khóa dòng `classes` trong transaction trước khi đếm và ghi danh, để hai yêu cầu cùng lúc không vượt chỗ.
- **Chống đơn đăng ký trùng:** `UNIQUE (class_id, contact_email, student_key, open_marker)`. Mỗi gia đình có tối đa một đơn đang chờ cho một học sinh ở một lớp; đơn bị từ chối rồi thì gửi lại được.
- **Đơn chưa xác nhận email** (`UNVERIFIED`) không hiện với chủ đơn vị. Liên kết sống 3 ngày; đơn quá hạn bị xóa khi lớp đó nhận đơn mới, để không giữ dữ liệu của người không xác nhận.
- **Duyệt đơn** tạo hồ sơ, liên kết phụ huynh và ghi danh trong một transaction. Nếu đã có học sinh trùng tên, chủ đơn vị phải chọn hồ sơ cũ hoặc xác nhận tạo mới. Chọn hồ sơ cũ thì không tự liên kết người gửi đơn làm phụ huynh, vì ai cũng gõ được tên một học sinh.

## 5. Lịch học và điểm danh (FR07, FR08)

```mermaid
erDiagram
    classes ||--o{ schedules : "lịch lặp"
    schedules |o--o{ class_sessions : "sinh ra"
    classes ||--o{ class_sessions : "có"
    rooms |o--o{ class_sessions : "diễn ra tại"
    memberships ||--o{ class_sessions : "đứng lớp"
    class_sessions |o--o{ class_sessions : "được học bù bởi"
    class_sessions ||--o{ attendance : "có"
    enrollments ||--o{ attendance : "của"

    schedules {
        uuid id PK
        uuid org_id FK
        uuid class_id FK
        uuid room_id FK "NULL với Lớp nhỏ"
        uuid teacher_membership_id FK
        int day_of_week
        time start_time
        time end_time
        date effective_from
        date effective_to
    }
    class_sessions {
        uuid id PK
        uuid org_id FK
        uuid class_id FK
        uuid schedule_id FK "NULL nếu tạo tay"
        uuid room_id FK
        uuid teacher_membership_id FK
        date original_date "không đổi khi dời buổi"
        timestamp starts_at
        timestamp ends_at
        string status "SCHEDULED, HELD, CANCELLED"
        uuid makeup_of_session_id FK "chỉ có ở buổi bù"
    }
    attendance {
        uuid id PK
        uuid org_id FK
        uuid session_id FK
        uuid enrollment_id FK
        string status "PRESENT, LATE, ABSENT_EXCUSED, ABSENT_UNEXCUSED"
        int late_minutes
        string note
        uuid recorded_by FK "users"
    }
```

- **Trạng thái:** `schedules` và `class_sessions` đã tạo trong migration `V5` (thêm cột `cancel_reason`).
- `attendance`: tạo trong `V6`; `UNIQUE (session_id, enrollment_id)`, nên lưu lại nhiều lần không tạo dòng trùng. `class_sessions.attendance_version` tăng sau mỗi lần lưu để hai người không ghi đè nhau.
- **Ai có tên trong buổi học:** học sinh ghi danh ở cả ngày gốc lẫn ngày học thực tế. Buổi bù chỉ gồm em còn phải học bù: cả lớp nếu buổi gốc bị hủy, hoặc các em vắng có phép nếu buổi gốc đã diễn ra.
- `class_sessions`: `UNIQUE (schedule_id, original_date)`, nên sinh buổi nhiều lần không bị trùng.
- Mỗi dòng `schedules` là một thứ trong tuần. Đổi lịch thì kết thúc dòng cũ và tạo dòng mới; chỉ các buổi chưa điểm danh được thay. Buổi đã dời, đã hủy (nghỉ lễ) hoặc có buổi bù vẫn giữ nguyên.
- Đóng lớp sẽ hủy các buổi chưa diễn ra.
- Buổi bù trỏ về buổi gốc qua `makeup_of_session_id`. Buổi gốc có thể bị hủy (cả lớp học bù) hoặc vẫn diễn ra (chỉ học sinh vắng có phép học bù).
- Trùng giáo viên hoặc phòng khi `starts_at < ends_at` của buổi kia và ngược lại, bỏ qua buổi đã hủy. Service khóa dòng giáo viên và phòng trước khi kiểm tra.

## 6. Học phí, thanh toán và nhắc phí (FR09–FR12, FR25)

```mermaid
erDiagram
    classes ||--o{ fee_policies : "giá theo từng giai đoạn"
    enrollments ||--o{ invoices : "theo kỳ"
    invoices ||--o{ invoice_adjustments : "cộng hoặc trừ"
    invoices ||--o{ invoice_adjustments : "được điều chỉnh ở kỳ sau"
    invoices ||--o{ payments : "được trả bởi"
    payment_events |o--o{ payments : "trả cho"
    organizations ||--o{ payment_events : "nhận"
    organizations ||--o{ integrations : "kết nối"
    organizations ||--o{ sandbox_transfers : "giao dịch thử"
    organizations ||--o| reminder_settings : "có"
    invoices ||--o{ reminder_logs : "được nhắc"

    fee_policies {
        uuid id PK
        uuid org_id FK
        uuid class_id FK
        string fee_type "MONTHLY, PER_SESSION"
        decimal unit_price
        string excused_absence_rule "DEDUCT, CHARGE"
        date effective_from "ngày đầu tháng"
    }
    invoices {
        uuid id PK
        uuid org_id FK
        uuid enrollment_id FK
        string code "mã phiếu, dùng cho VietQR"
        date period_start "ngày đầu tháng"
        date due_date
        string fee_type "bản sao của giá"
        decimal unit_price
        string excused_absence_rule
        int lesson_count "N"
        int charged_count "B"
        json lessons "từng buổi: ngày, điểm danh, học bù, có tính tiền"
        string discount_type "bản sao của mức giảm"
        decimal discount_value
        decimal tuition_amount
        decimal discount_amount
        decimal total_amount
        string status "DRAFT, ISSUED, CANCELLED"
        boolean live_marker "TRUE hoặc NULL"
        timestamp issued_at
        timestamp cancelled_at
        string cancel_reason
    }
    invoice_adjustments {
        uuid id PK
        uuid org_id FK
        uuid invoice_id FK "phiếu mang khoản điều chỉnh"
        uuid adjusts_invoice_id FK "phiếu cũ được điều chỉnh"
        decimal amount "âm nếu là khoản trừ"
    }
    payments {
        uuid id PK
        uuid org_id FK
        uuid invoice_id FK
        string receipt_no "số biên lai"
        string method "CASH, TRANSFER"
        decimal amount
        decimal remaining_after "còn nợ in trên biên lai"
        date paid_on
        string note
        string status "CONFIRMED, CANCELLED"
        uuid recorded_by FK "users, NULL khi tự khớp"
        uuid event_id FK "giao dịch ngân hàng, nếu có"
        timestamp cancelled_at
        string cancel_reason
    }
    payment_events {
        uuid id PK
        uuid org_id FK
        string provider
        string provider_event_id
        decimal amount
        string content "nội dung chuyển khoản"
        timestamp occurred_at
        uuid invoice_id FK "phiếu có mã trong nội dung"
        string status "PENDING, MATCHED, REJECTED"
        timestamp rejected_at
        uuid rejected_by FK "users"
        string reject_reason
    }
    integrations {
        uuid id PK
        uuid org_id FK
        string type "PAYMENT, ZALO_OA"
        string provider "SANDBOX"
    }
    sandbox_transfers {
        uuid id PK
        uuid org_id FK
        decimal amount
        string content
    }
    reminder_settings {
        uuid id PK
        uuid org_id FK
        boolean enabled
        json offsets_days "ví dụ -3, 0, 3"
        json channels "ZALO, EMAIL, IN_APP"
    }
    reminder_logs {
        uuid id PK
        uuid org_id FK
        uuid invoice_id FK
        uuid guardian_id FK
        string channel
        string dedupe_key
        string status "PENDING, SENT, FAILED, SKIPPED"
        int attempts
        string last_error
    }
```

- `fee_policies`: `UNIQUE (class_id, effective_from)`. Giá áp dụng từ `effective_from` cho đến giá kế tiếp. Chỉ thêm hoặc sửa được giá của những tháng chưa có phiếu phát hành.
- `enrollments` có thêm `discount_type` (NONE, PERCENT, AMOUNT) và `discount_value`, áp dụng cho mọi phiếu lập từ đó về sau.
- `invoices`: `UNIQUE (enrollment_id, period_start, live_marker)`. Phiếu hủy có `live_marker` NULL nên có thể lập lại. `UNIQUE (org_id, code)`.
- Phiếu chép lại giá, mức giảm và từng buổi học đã dùng để tính, không trỏ tới `fee_policies`. Nhờ vậy không thay đổi nào về sau chạm được tới phiếu cũ.
- Phiếu đã phát hành chỉ đổi được hạn đóng hoặc bị hủy kèm lý do.
- `invoice_adjustments`: `UNIQUE (invoice_id, adjusts_invoice_id)`, số tiền khác 0.
- **Còn nợ = `total_amount` − tổng `payments` có trạng thái CONFIRMED.** Không lưu số nợ thành cột. "Đóng một phần", "đã đóng", "quá hạn" cũng được suy ra khi đọc.
- `payment_events`: `UNIQUE (org_id, provider, provider_event_id)`, nên webhook gửi lặp chỉ ghi một lần. Giao dịch chưa khớp phiếu nằm ở bảng này; dòng `payments` chỉ có khi tiền đã thuộc về một phiếu. Một giao dịch có thể trả cho nhiều phiếu; phần chưa khớp = `amount` − tổng `payments` CONFIRMED của giao dịch đó.
- `integrations`: `UNIQUE (org_id, type)`. Khóa của cổng thử được suy ra từ khóa của máy chủ và `id` của kết nối, nên không lưu ở đâu. Cổng thật sẽ cần thêm cột lưu khóa đã mã hóa.
- `sandbox_transfers` đóng vai ngân hàng của cổng thử: có giao dịch để hỏi lại khi thông báo bị mất.
- `payments`: `UNIQUE (org_id, receipt_no)`. Khoản ghi sai được hủy kèm lý do, không bị xóa. `remaining_after` chỉ để in lại đúng biên lai cũ, không dùng để tính nợ.
- `reminder_logs`: `UNIQUE (org_id, dedupe_key)`; khóa gồm phiếu, người nhận, mốc nhắc và kênh.

## 7. Học tập và thông báo (FR14–FR20)

```mermaid
erDiagram
    classes ||--o{ assignments : "giao"
    assignments ||--o{ submissions : "nhận"
    enrollments ||--o{ submissions : "nộp"
    classes ||--o{ materials : "có"
    materials |o--o| files : "nội dung"
    assignments |o--o{ files : "đính kèm"
    submissions |o--o{ files : "đính kèm"
    files ||--o| file_contents : "khi lưu trong DB"
    classes ||--o{ assessments : "đầu điểm"
    assessments ||--o{ scores : "có"
    enrollments ||--o{ scores : "đạt"
    enrollments ||--o{ remarks : "được nhận xét"
    users ||--o{ notifications : "nhận"

    assignments {
        uuid id PK
        uuid org_id FK
        uuid class_id FK
        string title
        string description
        timestamp due_at
        int max_score "1 đến 100"
        boolean allow_resubmit
        string status "DRAFT, PUBLISHED, CLOSED"
    }
    submissions {
        uuid id PK
        uuid org_id FK
        uuid assignment_id FK
        uuid enrollment_id FK
        int attempt_no "lần nộp, tăng dần"
        string content
        timestamp submitted_at
        decimal score
        string feedback
        timestamp graded_at
        uuid graded_by FK "users"
        timestamp grade_published_at
    }
    files {
        uuid id PK
        uuid org_id FK
        uuid assignment_id FK "nhiều nhất một trong ba cột"
        uuid submission_id FK "khác NULL; cả ba NULL khi"
        uuid material_id FK "tệp vừa tải lên, chưa dùng"
        string storage_key UK "tên ngẫu nhiên"
        string name
        string type "PDF, JPEG, PNG, WEBP, DOC, DOCX"
        int size_bytes
        uuid uploaded_by FK "users"
    }
    file_contents {
        string storage_key PK
        bytes content
    }
    materials {
        uuid id PK
        uuid org_id FK
        uuid class_id FK
        string title
        string description
        string search_text "không dấu, để tìm kiếm"
        uuid added_by FK "users"
    }
    assessments {
        uuid id PK
        uuid org_id FK
        uuid class_id FK
        string title
        string term
        date assessed_on
        decimal max_score
        timestamp published_at
    }
    scores {
        uuid id PK
        uuid org_id FK
        uuid assessment_id FK
        uuid enrollment_id FK
        decimal score
    }
    remarks {
        uuid id PK
        uuid org_id FK
        uuid enrollment_id FK
        string term
        string content
        timestamp published_at
    }
    notifications {
        uuid id PK
        uuid org_id FK "NULL với thông báo nền tảng"
        uuid user_id FK
        string type
        string title
        string body
        timestamp read_at
    }
```

- `submissions`: `UNIQUE (assignment_id, enrollment_id)`; `scores`: `UNIQUE (assessment_id, enrollment_id)`.
- Mỗi học sinh có một dòng `submissions` cho mỗi bài. Nộp lại thì thay nội dung, tăng `attempt_no` và xóa điểm chưa công bố, vì giáo viên chỉ chấm lần nộp cuối. Thời điểm và tên tệp của từng lần nộp còn trong nhật ký.
- Không lưu cột "nộp muộn": nó được tính từ `submitted_at` và `due_at`, nên vẫn đúng khi giáo viên gia hạn.
- Nội dung tệp nằm ngoài database, dưới tên `storage_key`. Nơi không có ổ đĩa lâu dài thì dùng `file_contents` ([deploy.md](../deploy.md)).
- Gỡ tài liệu là xóa hẳn tệp; nhật ký giữ lại tên.
- Điểm phải nằm trong khoảng 0 đến `max_score`, kiểm tra ở service.
- Phụ huynh và học sinh chỉ thấy điểm, nhận xét khi thời điểm công bố khác NULL.

## 8. Index

Mỗi bảng nghiệp vụ có index bắt đầu bằng `org_id`. Các truy vấn thường dùng cần thêm:

| Bảng | Index | Dùng cho |
|---|---|---|
| `memberships` | `(user_id, status)` | Danh sách đơn vị khi đăng nhập |
| `enrollments` | `(org_id, class_id, status)`, `(org_id, student_id)` | Danh sách lớp, kiểm tra quyền phụ huynh và học sinh |
| `class_sessions` | `(org_id, starts_at)`, `(org_id, teacher_membership_id, starts_at)`, `(org_id, room_id, starts_at)` | Lịch tuần, kiểm tra trùng |
| `invoices` | `(org_id, period_start)`, `(org_id, enrollment_id)` | Phiếu theo kỳ, phiếu của một học sinh |
| `payments` | `(org_id, invoice_id)` | Số còn nợ |
| `notifications` | `(org_id, user_id, read_at)` | Hộp thông báo |
| `audit_events` | `(org_id, created_at)` | Tra cứu nhật ký |

## 9. Thứ tự tạo bảng

| Sprint | Bảng |
|---|---|
| 2 | Mục 3, `plans` và `subscriptions` |
| 3 | Mục 4 |
| 4 | Mục 5 |
| 5–6 | Mục 6 (nhắc phí ở sprint 8), sau đó phần bài tập, tài liệu của mục 7 |
| 8 | Điểm, nhận xét, thông báo, nhắc phí |

`invitations.student_id` và `guardian_id` đã được thêm ở sprint 3, cùng bảng `students` và `guardians`.
