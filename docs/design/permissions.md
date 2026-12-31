# Phân quyền 5 vai trò

## 1. Vai trò và phạm vi

| Vai trò | Phạm vi dữ liệu |
|---|---|
| OWNER | Toàn bộ đơn vị đang chọn |
| TEACHER | Các lớp đang được phân công trong đơn vị |
| PARENT | Các con có liên kết đã được chủ đơn vị xác nhận và chưa bị gỡ |
| STUDENT | Dữ liệu của chính mình và các lớp đã ghi danh |
| SUPER_ADMIN | Thông tin vận hành của các đơn vị; không đọc hồ sơ học sinh hay giao dịch |

## 2. Bảng quyền

**T** tạo, **X** xem, **S** sửa (gồm đổi trạng thái), **—** không có quyền. Phạm vi luôn theo mục 1.

| Chức năng | OWNER | TEACHER | PARENT | STUDENT | SUPER_ADMIN |
|---|---|---|---|---|---|
| Cấu hình đơn vị, tài khoản nhận tiền | X S | — | — | — | — |
| Danh sách đơn vị, khóa/mở đơn vị | — | — | — | — | X S |
| Gói cước của đơn vị ([plans.md](plans.md)) | X | — | — | — | T X S |
| Giáo viên: mời, khóa, phân công ¹ | T X S | — | — | — | — |
| Phòng học ¹ | T X S | — | — | — | — |
| Hồ sơ học sinh | T X S | X | X | X | — |
| Phụ huynh: liên hệ, liên kết, lời mời | T X S | — | — | — | — |
| Lớp học | T X S | X | X | X | — |
| Ghi danh, rút lớp | T X S | X | X | X | — |
| Duyệt yêu cầu tuyển sinh | X S | — | — | — | — |
| Lịch học, dời, hủy, học bù | T X S | T X S | X | X | — |
| Điểm danh | T X S | T X S | X | X | — |
| Chính sách học phí | T X S | — | — | — | — |
| Phiếu học phí, công nợ | T X S | — | X ² | — | — |
| Ghi thu tiền, đối soát | T X S | — | — | — | — |
| Mã VietQR, biên lai | X | — | X | — | — |
| Bài tập | T X S | T X S | X ² | X ² | — |
| Nộp bài | X | X | X | T X | — |
| Chấm bài, công bố điểm | T X S | T X S | X ² | X ² | — |
| Tài liệu lớp | T X S | T X S | X | X | — |
| Điểm kiểm tra, nhận xét | T X S | T X S | X ² | X ² | — |
| Tiến bộ, chuyên cần | X | X | X | X | — |
| Dashboard | X | X (không có tài chính) | — | — | — |
| Báo cáo tài chính, giáo viên | X | — | — | — | — |
| Nhập học sinh từ Excel | T | — | — | — | — |
| Xuất Excel học sinh, điểm danh | X | X | — | — | — |
| Xuất Excel học phí, công nợ | X | — | — | — | — |
| Nhắc học phí, Zalo, cổng thanh toán | T X S | — | — | — | — |
| Nhật ký thao tác | X | — | — | — | — |
| Thông báo của chính mình | X S | X S | X S | X S | X S |

¹ Chỉ có ở mô hình Trung tâm, cần gói Business. Các trường hợp khác bị chặn ở API, không chỉ ẩn menu.
² Chỉ dữ liệu đã phát hành hoặc đã công bố, không thấy bản nháp.

Phụ huynh và học sinh xem lớp, ghi danh qua hồ sơ học sinh (`GET /api/students/{id}`), không mở được trang lớp hay danh sách bạn cùng lớp. Lớp nháp chỉ chủ đơn vị thấy.

Bảng này cho biết vai trò nào được làm gì. Đơn vị còn phải có gói cước chứa chức năng đó; xem [plans.md](plans.md).

Khách chưa đăng nhập xem được bảng giá, lớp đang mở tuyển và gửi yêu cầu đăng ký. Trang này không trả về danh sách hay thông tin học sinh, và luôn trả lời giống nhau dù đơn đã có hay chưa. Đơn chỉ tới chủ đơn vị sau khi người gửi mở liên kết trong email. Mỗi địa chỉ IP gửi tối đa 20 đơn mỗi giờ, mỗi email tối đa 5 đơn mỗi giờ.

## 3. Thứ tự kiểm tra một request

1. **Xác thực JWT.** Thiếu, sai hoặc hết hạn → `401`.
2. **Lấy ngữ cảnh** `user_id`, `org_id`, `role` từ JWT. Client gửi `org_id` khác thì bỏ qua.
3. **Kiểm tra trạng thái hiện tại trong database:** tài khoản, membership và đơn vị đều ACTIVE. Không đạt → `403`. Vì kiểm tra ở mỗi request nên khóa giáo viên hoặc đơn vị có hiệu lực ngay, không phải chờ JWT hết hạn.
4. **Kiểm tra vai trò** với chức năng. Không đạt → `403`.
5. **Kiểm tra gói cước** của đơn vị có chức năng đó. Không có → `403` với mã `PLAN_UPGRADE_REQUIRED`.
6. **Tìm đối tượng theo `id` và `org_id`**, rồi kiểm tra phạm vi lớp, con hoặc bản thân. Không đạt → `404`, để không lộ việc đối tượng có tồn tại hay không.
7. **Kiểm tra giới hạn lớp, học sinh** khi tạo mới. Vượt → `409` với mã `PLAN_LIMIT_REACHED`.

Cổng thanh toán báo tiền về `/api/webhooks/payments/{orgId}` mà không đăng nhập. Thông báo chỉ được nhận khi chữ ký khớp khóa của đúng đơn vị đó; sai chữ ký, đơn vị không tồn tại hay chưa kết nối đều trả về cùng một lỗi `401`.

Tệp chỉ tải được qua `/api/files/{id}/download`, không có đường dẫn công khai. Người không thuộc bảng dưới đây nhận `404`:

| Tệp | Ai mở được |
|---|---|
| Tài liệu của lớp | Chủ đơn vị, giáo viên của lớp; học sinh đang học lớp đó và phụ huynh của em |
| Đính kèm của bài tập | Như trên, khi bài đã giao. Bản nháp chỉ chủ đơn vị và giáo viên của lớp mở được |
| Bài học sinh nộp | Chủ đơn vị, giáo viên của lớp; chính em đó và phụ huynh, kể cả sau khi em rời lớp |
| Tệp vừa tải lên, chưa gắn vào đâu | Người tải lên |

SUPER_ADMIN dùng JWT không có `org_id` và chỉ gọi được `/api/admin/**` cùng các API tài khoản, thông báo cá nhân. Muốn đổi đơn vị hoặc vai trò, người dùng gọi `/api/auth/switch-organization` để kiểm tra membership và nhận JWT mới.

## 4. Các ca kiểm thử bắt buộc

Dùng hai đơn vị A và B có dữ liệu giống nhau.

| # | Tình huống | Kết quả |
|---|---|---|
| 1 | OWNER A đọc hoặc sửa học sinh của B theo `id` | `404`, dữ liệu B không đổi |
| 2 | OWNER A gửi `org_id` của B trong body khi tạo học sinh | Học sinh thuộc A |
| 3 | OWNER A ghi danh học sinh của B vào lớp của A | `404`; ghi thẳng vào database cũng bị khóa ngoại chặn |
| 4 | Danh sách và file xuất của A | Không có dòng nào của B |
| 5 | TEACHER mở lớp cùng đơn vị nhưng không được phân công | `404` |
| 6 | TEACHER xem phiếu học phí | `403` |
| 7 | PARENT xem phiếu của học sinh chưa liên kết | `404` |
| 8 | STUDENT xem điểm chưa công bố | Không có trong kết quả |
| 9 | SUPER_ADMIN gọi API hồ sơ học sinh | `403` |
| 10 | Giáo viên vừa bị khóa dùng JWT còn hạn | `403` |
| 11 | Thông báo thanh toán ký bằng khóa của B gửi tới địa chỉ của A | `401`, không ghi gì |
| 12 | STUDENT hoặc PARENT tải tệp của lớp mà em không học, hoặc đã rời | `404` |
| 13 | STUDENT tải bài nộp của bạn cùng lớp | `404` |
| 14 | STUDENT mở bài tập còn là bản nháp, hoặc tệp của nó | `404` |
