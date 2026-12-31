# Tự thử TutorHub, bản giữa kỳ

Tài liệu cho mentor và người dùng thử. Đi hết sáu phần mất khoảng 15 phút, dùng được cả trên điện thoại.

**Địa chỉ:** chưa có, sẽ ghi ở đây sau khi triển khai theo [deploy.md](deploy.md).

Các tài khoản mẫu dùng chung một mật khẩu, được gửi riêng cho người thử. Toàn bộ tên người và số liệu trong trung tâm mẫu là dữ liệu bịa.

| Vai trò | Email | Thấy gì |
|---|---|---|
| Chủ trung tâm | `chu@example.com` | Mọi lớp, học sinh, giáo viên, phòng và học phí |
| Giáo viên | `nam@example.com` | Chỉ lớp Toán 9A |
| Phụ huynh | `phuhuynh@example.com` | Chỉ hai con của mình |
| Học sinh | `hocsinh@example.com` | Lịch học, bài tập, tài liệu và hồ sơ của mình (em Phạm Ngọc Diệp) |

Trang có thể mất khoảng một phút để mở nếu lâu chưa có ai dùng.

## 1. Tạo lớp và ghi danh

1. Đăng nhập bằng tài khoản chủ trung tâm, mở **Lớp học**.
2. Trong khung **Thêm lớp**, nhập tên lớp "Lý 9", môn "Vật lý", sĩ số tối đa 10, rồi bấm **Thêm lớp**.
3. Mở lớp vừa tạo. Ở ô **Tìm học sinh**, gõ "Gia Huy" rồi bấm **Ghi danh**.

## 2. Xếp lịch và thấy cảnh báo trùng

1. Mở **Lịch học**, bấm **Tạo lịch lặp** và chọn lớp "Lý 9".
2. Chọn **T3**, từ 18:00 đến 19:30, **Phòng 101**, "Đến ngày" cách hôm nay khoảng hai tháng, rồi bấm **Tạo lịch**.
3. Hệ thống báo Phòng 101 đang có lớp Toán 9A và gợi ý phòng trống. Bấm **Dùng gợi ý**, rồi **Tạo lịch**.

Nếu có người đã thử trước, hệ thống báo cô Hoa cũng đang bận giờ đó. Hãy chọn thứ hoặc giờ khác.

## 3. Điểm danh

1. Mở **Điểm danh**. Buổi gần nhất chưa điểm danh nằm ở mục **Chưa điểm danh**.
2. Bấm **Điểm danh**. Mọi học sinh được đặt sẵn là có mặt, chỉ cần đổi người vắng hoặc đi muộn, rồi bấm **Lưu điểm danh**.
3. Mở lớp **Toán 9A**, tab **Chuyên cần**, để xem bảng cả tháng và tỷ lệ đi học.

## 4. Học phí và thanh toán

1. Mở **Phiếu học phí**. Đầu trang là số đã phát hành, đã thu và còn nợ của kỳ đang chọn.
2. Chọn **Chưa đóng**, rồi mở phiếu của Ngô Phương Thảo. Phiếu ghi rõ buổi nào tính tiền, buổi nào không và vì sao, kèm mã VietQR.
3. Bấm **Thử chuyển khoản**, rồi **Gửi giao dịch thử**. Cổng mẫu báo giao dịch về như một ngân hàng, nhưng không có tiền thật. Phiếu tự chuyển sang **Đã đóng** và có **Biên lai**.
4. Mở **Thanh toán**. Hai khoản ở mục **Cần xử lý** là một lần chuyển thiếu tiền và một lần ghi sai nội dung. Hệ thống không tự đoán mà để chủ trung tâm quyết định.

Nếu phiếu ở bước 2 đã đóng vì có người thử trước, hãy chọn một phiếu khác.

## 5. Bài tập

1. Đăng xuất rồi vào bằng tài khoản giáo viên, mở **Bài tập**. Ở dòng "Đề luyện số 5", bấm **Chấm bài**. Bài nộp muộn được ghi rõ muộn bao lâu.
2. Bấm **Chấm** ở dòng Phạm Ngọc Diệp. Xem hai ảnh bài làm, nhập điểm và nhận xét, rồi bấm **Lưu**.
3. Đăng xuất rồi vào bằng tài khoản học sinh, mở **Bài tập**. "Đề luyện số 5" ghi **Chờ công bố điểm**: học sinh chỉ thấy điểm sau khi giáo viên bấm **Công bố điểm**.
4. Ở dòng "Đề luyện số 6", bấm **Làm bài**, viết vài dòng hoặc thêm ảnh, rồi bấm **Nộp bài**.

## 6. Quyền của từng vai trò

1. Vào bằng tài khoản giáo viên: chỉ có lớp Toán 9A, không sửa được danh sách học sinh và không thấy học phí.
2. Vào bằng tài khoản phụ huynh: chỉ thấy Phạm Ngọc Diệp và Phạm Gia Huy.

## Gửi góp ý

Với mỗi chỗ vướng, xin ghi: đang làm bước nào, mong đợi điều gì, thực tế thấy gì. Góp ý được đưa vào [feedback.md](feedback.md) kèm việc cần làm.

Cổng phụ huynh đầy đủ, điểm kiểm tra và nhận xét, thông báo, nhắc học phí và báo cáo chưa có trong bản này; chúng thuộc sprint 8.
