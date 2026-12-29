# Gói cước Free, Premium, Business

Đây là tiền đơn vị trả cho TutorHub, tách biệt với học phí phụ huynh trả cho đơn vị ([tuition.md](tuition.md)). Trạng thái: đã có bảng dữ liệu, kích hoạt gói bằng tay, chặn giáo viên, phòng học (sprint 2), giới hạn số lớp, số học sinh và nhập Excel (sprint 3). Các chức năng Premium sẽ được chặn khi làm chức năng tương ứng.

## 1. Ba gói

| | Free | Premium | Business |
|---|---|---|---|
| Đối tượng | Giáo viên cá nhân | Giáo viên chuyên nghiệp | Trung tâm dạy thêm |
| Giá mỗi tháng | 0đ | 99.000đ | 299.000đ |
| Số lớp | 2 | Không giới hạn | Không giới hạn |
| Số học sinh | 60 | Không giới hạn | Không giới hạn |

Mỗi gói gồm toàn bộ chức năng của gói thấp hơn. Trợ lý AI không nằm trong gói nào và không thuộc phạm vi hiện tại.

## 2. Chức năng theo gói

| Chức năng | Free | Premium | Business | FR | Mã chặn |
|---|---|---|---|---|---|
| Học sinh, phụ huynh | ✅ | ✅ | ✅ | FR04 | |
| Lịch học, học bù | ✅ | ✅ | ✅ | FR07 | |
| Điểm danh | ✅ | ✅ | ✅ | FR08 | |
| Học phí, công nợ | ✅ | ✅ | ✅ | FR09, FR10 | |
| VietQR, tự động xác nhận thanh toán | ✅ | ✅ | ✅ | FR11, FR12 | |
| Nhắc học phí tự động | ✅ | ✅ | ✅ | FR25 | |
| Cổng phụ huynh | ✅ | ✅ | ✅ | FR13 | |
| Giao bài, nộp bài, chấm điểm | ✅ | ✅ | ✅ | FR15, FR16 | |
| Kho tài liệu theo lớp | ✅ | ✅ | ✅ | FR17 | |
| Nhận xét học sinh | ✅ | ✅ | ✅ | FR18 | |
| Nhập, xuất Excel | ❌ | ✅ | ✅ | FR22 | `EXCEL` |
| Báo cáo đối soát nâng cao | ❌ | ✅ | ✅ | FR21 | `ADVANCED_REPORTS` |
| Biểu đồ tiến bộ học sinh | ❌ | ✅ | ✅ | FR19 | `PROGRESS_CHARTS` |
| Thông báo email, Zalo tổng quát | ❌ | ✅ | ✅ | FR20 | `EXTERNAL_NOTIFICATIONS` |
| Trắc nghiệm tự chấm | ❌ | ✅ | ✅ | Mới ¹ | `AUTO_QUIZ` |
| Quản lý nhiều giáo viên | ❌ | ❌ | ✅ | FR03 | `MULTI_TEACHER` |
| Phân quyền nhân sự | ❌ | ❌ | ✅ | FR03 | `MULTI_TEACHER` |
| Quản lý phòng học | ❌ | ❌ | ✅ | FR03 | `ROOMS` |
| Quản lý nhiều cơ sở | ❌ | ❌ | ✅ | Mới ¹ | `MULTI_BRANCH` |
| Tính lương giáo viên | ❌ | ❌ | ✅ | Mới ¹ | `TEACHER_PAYROLL` |

¹ Chưa có trong FR01–FR25 và đang được spec xếp ngoài MVP. Chưa thiết kế bảng dữ liệu và chưa xếp lịch. Khi chưa làm xong, trang giá phải ghi "Sắp có".

Chức năng không liệt kê ở trên (tuyển sinh trực tuyến, cổng học sinh, nhật ký thao tác, thông báo trong ứng dụng) có ở mọi gói.

## 3. Ranh giới giữa miễn phí và trả phí

| Chỗ dễ nhầm | Cách hiểu trong thiết kế này |
|---|---|
| Nhắc học phí và thông báo Zalo, email | Nhắc học phí miễn phí ở mọi kênh, kể cả Zalo và email. Premium mở email, Zalo cho các thông báo khác như đổi lịch, giao bài, có điểm |
| Email hệ thống | Xác minh tài khoản, OTP, đặt lại mật khẩu, lời mời, xác nhận và kết quả đăng ký học luôn được gửi |
| Đối soát và báo cáo đối soát nâng cao | Free vẫn xem và xử lý từng giao dịch lệch, xem tổng thực thu và công nợ. Premium thêm báo cáo theo kỳ, theo lớp |
| Điểm và biểu đồ | Free vẫn xem điểm, nhận xét và dữ liệu chuyên cần. Premium thêm biểu đồ. Phụ huynh, học sinh được hưởng theo gói của đơn vị |
| Phân quyền nhân sự | Mời, khóa và phân công giáo viên theo lớp. Không gồm việc tự tạo vai trò mới |

## 4. Giới hạn và quy tắc

1. **Gói thuộc về đơn vị**, không thuộc về tài khoản. Đơn vị mới mặc định là Free.
2. **Đếm lớp:** mọi lớp chưa đóng, gồm cả bản nháp. **Đếm học sinh:** mọi hồ sơ chưa lưu trữ, mỗi học sinh tính một lần dù học nhiều lớp.
3. **Kiểm tra giới hạn ở mọi đường tạo dữ liệu:** tạo mới, mở lại lớp, khôi phục hồ sơ, duyệt tuyển sinh, nhập Excel. Khóa dòng `organizations` trong transaction trước khi đếm để hai yêu cầu cùng lúc không vượt giới hạn.
4. **Mô hình Trung tâm cần gói Business.** Free và Premium dùng mô hình Lớp nhỏ.
5. **Hết hạn hoặc hạ gói không xóa dữ liệu:**
   - Vượt giới hạn lớp hoặc học sinh: vẫn dùng dữ liệu cũ, chỉ không tạo thêm được.
   - Chức năng trả phí bị khóa; mở lại nguyên trạng khi nâng gói.
   - Giáo viên được mời tạm mất quyền truy cập; chủ đơn vị vẫn quản lý được mọi lớp.
6. **Backend quyết định quyền theo gói.** Frontend chỉ ẩn hoặc gắn nhãn nâng cấp. Gói được đọc từ database, không lưu trong JWT, nên đổi gói có hiệu lực ngay.

| Trường hợp | HTTP | `code` |
|---|---|---|
| Gói không có chức năng | `403` | `PLAN_UPGRADE_REQUIRED` |
| Vượt số lớp hoặc số học sinh | `409` | `PLAN_LIMIT_REACHED` |
| Có gói Business nhưng đang dùng mô hình Lớp nhỏ | `403` | `CENTER_MODEL_REQUIRED` |

## 5. Dữ liệu

```mermaid
erDiagram
    plans ||--o{ subscriptions : "được chọn"
    organizations ||--o{ subscriptions : "đăng ký"
    users ||--o{ subscriptions : "kích hoạt"

    plans {
        string code PK "FREE, PREMIUM, BUSINESS"
        string name
        decimal monthly_price
        int max_classes "NULL là không giới hạn"
        int max_students "NULL là không giới hạn"
    }
    subscriptions {
        uuid id PK
        uuid org_id FK
        string plan_code FK "PREMIUM, BUSINESS"
        decimal price_at_purchase "giữ giá lúc mua"
        timestamp starts_at
        timestamp ends_at
        boolean active_marker "TRUE khi đang chạy, NULL khi đã kết thúc"
        uuid activated_by FK "SUPER_ADMIN"
        string note "mã chuyển khoản"
    }
```

- Kích hoạt lại cùng gói thì cộng thêm thời hạn. Kích hoạt gói khác thì gói mới bắt đầu ngay và thay gói cũ, thời hạn còn lại của gói cũ không được cộng.
- `subscriptions`: `UNIQUE (org_id, active_marker)`, nên mỗi đơn vị có tối đa một gói trả phí đang chạy.
- **Gói hiện hành** là gói có `active_marker` TRUE và thời điểm hiện tại nằm trong `[starts_at, ends_at)`. Không có dòng phù hợp thì là Free, nên gói hết hạn đúng giờ mà không phụ thuộc tác vụ chạy nền.
- Giá và giới hạn nằm trong bảng `plans`. Chức năng của từng gói nằm trong một enum ở backend, vì mỗi chức năng mới đều cần code đi kèm.

## 6. Mua gói

MVP kích hoạt bằng tay: chủ đơn vị chuyển khoản cho TutorHub, SUPER_ADMIN kiểm tra rồi kích hoạt gói và thời hạn. Mỗi lần kích hoạt hoặc hủy đều ghi nhật ký. Tự động thu tiền, gia hạn và xuất hóa đơn để giai đoạn sau.

Tiền mua gói không đi vào bảng `payments`, vì bảng đó chỉ chứa học phí của đơn vị.

| Method | Endpoint dự kiến | Quyền |
|---|---|---|
| GET | `/api/plans` | Công khai |
| GET | `/api/organization` | OWNER: gói, hạn dùng, giới hạn và số lớp, học sinh đã dùng (đã có) |
| POST | `/api/admin/organizations/{id}/subscriptions` | SUPER_ADMIN: kích hoạt, gia hạn hoặc đổi gói (đã có) |
| DELETE | `/api/admin/organizations/{id}/subscriptions/current` | SUPER_ADMIN: hủy gói, đưa về Free |

## 7. Ca kiểm thử bắt buộc

| # | Tình huống | Kết quả |
|---|---|---|
| 1 | Free có 2 lớp, tạo lớp thứ 3 | `409 PLAN_LIMIT_REACHED` |
| 2 | Free có 59 học sinh, hai yêu cầu tạo cùng lúc | Đúng một yêu cầu thành công |
| 3 | Free có 60 học sinh, duyệt tuyển sinh một học sinh mới | `409`, không tạo hồ sơ hay ghi danh dở dang |
| 4 | Free gọi thẳng API xuất Excel | `403 PLAN_UPGRADE_REQUIRED` |
| 5 | Free bật nhắc học phí qua Zalo | Thành công |
| 6 | Premium mời giáo viên hoặc tạo phòng | `403 PLAN_UPGRADE_REQUIRED` |
| 7 | Premium có 5 lớp hết hạn | 5 lớp vẫn dùng được, không tạo được lớp thứ 6 |
| 8 | Business hết hạn rồi mua lại | Giáo viên, phòng và phân công còn nguyên |
| 9 | OWNER tự gọi API kích hoạt gói | `403` |
| 10 | Đơn vị A mua gói | Gói của đơn vị B không đổi |

## 8. Thứ tự làm đề xuất

| Khi nào | Việc |
|---|---|
| Sprint 2 (xong) | Hai bảng trên, bộ kiểm tra gói dùng chung, chặn giáo viên và phòng, màn SUPER_ADMIN kích hoạt gói |
| Sprint 3 | Giới hạn lớp và học sinh, chặn nhập Excel (xong) |
| Sprint 8 | Hủy gói, trang giá, chặn biểu đồ, báo cáo và thông báo |
| Sau MVP | Trắc nghiệm tự chấm, nhiều cơ sở, lương giáo viên, tự động thu tiền gói |
