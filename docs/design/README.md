# Thiết kế dữ liệu, phân quyền, học phí và gói cước

Tài liệu cho task IOC "Thiết kế dữ liệu nhiều đơn vị và quyền" (sprint 1). Đây là bản thiết kế; các bảng sẽ được tạo bằng Flyway ở từng sprint tương ứng.

| Tài liệu | Nội dung |
|---|---|
| [erd.md](erd.md) | ERD theo nhóm chức năng, cách dùng `org_id` để cách ly dữ liệu |
| [permissions.md](permissions.md) | Bảng quyền của 5 vai trò và cách kiểm tra quyền |
| [tuition.md](tuition.md) | Quy tắc tính học phí và 5 ví dụ số |
| [plans.md](plans.md) | Ba gói Free, Premium, Business: chức năng, giới hạn, dữ liệu |

## Các điểm cần mentor xác nhận

Thiết kế đang dùng cột "Đề xuất". Nếu mentor chọn khác, cần sửa tài liệu trước khi làm phần liên quan.

| # | Câu hỏi | Đề xuất | Ảnh hưởng nếu đổi |
|---|---|---|---|
| 1 | Lập phiếu học phí trước hay sau khi học? | Sau khi kỳ kết thúc, để biết đủ điểm danh | Thu trước cần bù trừ sang kỳ sau thường xuyên hơn |
| 2 | Vắng có phép và không học bù thì có trừ tiền không? | Có trừ; từng lớp có thể chọn không trừ | Ví dụ 2 và 5 |
| 3 | Vắng không phép có tính tiền không? | Có tính | Ví dụ 2 và 4 |
| 4 | Làm tròn thế nào? | Đến 1.000đ gần nhất, từ 500đ thì làm tròn lên | Ví dụ 2 |
| 5 | Giáo viên có được xem số điện thoại, email của phụ huynh không? | Không, chỉ chủ đơn vị xem | Bảng quyền, dòng "Phụ huynh" |
| 6 | Học sinh đã rút khỏi lớp còn xem được gì? | Xem lại điểm và bài đã nộp; không xem tài liệu, bài tập mới | Bảng quyền, cổng học sinh |
| 7 | Có thêm 3 gói cước vào phạm vi không? Spec đã nộp đang để "thu phí thuê bao SaaS" ngoài MVP | Có: giới hạn theo gói và kích hoạt bằng tay; chưa tự động thu tiền | Thêm việc ở sprint 2, 3, 8 và cần sửa spec |
| 8 | Trắc nghiệm tự chấm, nhiều cơ sở, lương giáo viên có làm trong 9 tuần không? | Không, làm sau MVP và ghi "Sắp có" | Cần thêm sprint hoặc bỏ bớt chức năng khác |
| 9 | Business hết hạn thì giáo viên được mời có bị khóa ngay không? | Có, dữ liệu giữ nguyên | Quy tắc hạ gói trong plans.md |
