# Cách tính học phí

## 1. Công thức

Mỗi học sinh có một phiếu cho mỗi lớp trong mỗi tháng. Phiếu được lập sau khi tháng kết thúc.

| Ký hiệu | Ý nghĩa |
|---|---|
| **N** | Số buổi của lớp trong tháng theo lịch gốc. Tính cả buổi bị hủy, không tính buổi học bù |
| **B** | Số buổi phải trả tiền của học sinh, theo mục 2 |

```
Học phí theo tháng = làm tròn(giá tháng × B ÷ N)
Học phí theo buổi  = làm tròn(giá buổi × B)

Tổng phiếu = học phí − giảm giá ± điều chỉnh kỳ trước
```

- **Làm tròn** đến 1.000đ gần nhất, từ 500đ thì làm tròn lên. Nhân trước, chia sau; không làm tròn đơn giá một buổi.
- **Giảm giá** theo % được tính trên học phí đã làm tròn, rồi làm tròn tiếp. Giảm số tiền cố định không vượt quá học phí.
- Theo tháng, học đủ thì trả đúng giá tháng, dù tháng có 8 hay 9 buổi. Lớp khai giảng giữa tháng cũng vậy, vì N chỉ gồm các buổi đã xếp; muốn thu ít hơn thì đặt giá riêng cho tháng đó.
- N = 0 thì không lập dòng học phí.

## 2. Buổi nào phải trả tiền?

Chỉ xét buổi có ngày gốc nằm trong thời gian học sinh ghi danh, tính cả ngày vào và ngày rút.

| Tình huống ở buổi gốc | Tính tiền? |
|---|---|
| Có mặt hoặc đi muộn | Có |
| Vắng không phép | Có |
| Vắng có phép, chưa học bù | Không ¹ |
| Vắng có phép, đã học bù | Có, một lần cho buổi gốc |
| Lớp hủy buổi, chưa học bù | Không |
| Lớp hủy buổi, đã học bù | Có, một lần cho buổi gốc |

¹ Theo quy định mặc định `DEDUCT`. Lớp chọn `CHARGE` thì vẫn tính tiền.

- Buổi học bù **không bao giờ được đếm thêm**; nó chỉ khiến buổi gốc được tính tiền.
- "Đã học bù" nghĩa là buổi bù đã diễn ra và học sinh có mặt, đi muộn hoặc vắng không phép ở buổi đó.
- Còn buổi chưa điểm danh thì chưa được phát hành phiếu; hệ thống liệt kê các buổi còn thiếu, kể cả buổi học bù đã diễn ra.

## 3. Thay đổi sau khi đã phát hành

Phiếu đã phát hành không bị sửa. Nếu sau đó học sinh học bù hoặc điểm danh được sửa, hệ thống tính lại tháng cũ **bằng giá và chính sách cũ**, rồi đưa phần chênh lệch vào phiếu kỳ sau:

```
Điều chỉnh = số tiền tháng cũ sau khi tính lại − số tiền tháng cũ đã tính
```

"Đã tính" gồm cả những lần điều chỉnh trước cho tháng đó, nên một thay đổi không bị cộng hai lần. Nếu khoản trừ lớn hơn phiếu kỳ sau, phiếu đó bằng 0đ và phần còn lại chuyển tiếp. Hoàn tiền mặt nằm ngoài MVP.

Sau khi tháng có phiếu phát hành:

- Không thêm hoặc bớt được buổi học của tháng đó, vì N quyết định đơn giá mỗi buổi. Sửa điểm danh và học bù thì vẫn được.
- Giá mới chỉ áp dụng từ đầu một tháng chưa có phiếu phát hành.
- Phiếu lập sai thì hủy kèm lý do rồi lập lại. Phải hủy phiếu mới trước phiếu cũ mà nó điều chỉnh, và phải hủy các khoản thu của phiếu trước.

## 4. Thu tiền

```
Còn nợ = tổng phiếu đã phát hành − các khoản thu đã xác nhận
```

- Một phiếu có thể đóng nhiều lần, bằng tiền mặt hoặc chuyển khoản. Mỗi lần thu có một biên lai với số riêng.
- Không thu quá số còn nợ.
- Khoản ghi nhầm thì hủy kèm lý do; số biên lai đó không dùng lại.
- Mã VietQR trên phiếu có sẵn số tiền còn nợ và mã phiếu trong nội dung chuyển khoản.

## 5. Năm ví dụ

### Ví dụ 1: Vào lớp giữa kỳ, tính theo tháng

Toán 9A, giá 800.000đ/tháng, học thứ Ba và thứ Năm. Tháng 01/2027 có các buổi 5, 7, 12, 14, 19, 21, 26, 28 → **N = 8**.
An vào lớp ngày 14/01 và đi học đủ các buổi 14, 19, 21, 26, 28 → **B = 5**.

800.000 × 5 ÷ 8 = **500.000đ**

### Ví dụ 2: Vắng có phép và vắng không phép, tính theo tháng

Anh 8, giá 1.000.000đ/tháng, học thứ Ba, Năm, Bảy. Tháng 01/2027 có 4 + 4 + 5 buổi → **N = 13**.
Bình vắng có phép ngày 12/01 và không học bù (trừ), vắng không phép ngày 19/01 (vẫn tính) → **B = 12**.

1.000.000 × 12 ÷ 13 = 923.076,9 → làm tròn **923.000đ**

Nếu lớp chọn không trừ buổi vắng có phép thì B = 13 và phiếu là 1.000.000đ.

### Ví dụ 3: Vắng có phép rồi học bù trong tháng, tính theo buổi

Văn 7, giá 120.000đ/buổi, học thứ Hai và thứ Tư. Tháng 01/2027 có các buổi 4, 6, 11, 13, 18, 20, 25, 27 → **N = 8**.
Chi vắng có phép ngày 11/01 và học bù ngày 16/01. Buổi 11/01 được tính tiền, buổi 16/01 không đếm thêm → **B = 8**, không phải 9.

120.000 × 8 = **960.000đ**

### Ví dụ 4: Lớp hủy buổi và có giảm giá, tính theo buổi

Cũng lớp Văn 7, nhưng xét một phương án khác: buổi 20/01 bị lớp hủy, không học bù.
Dũng được giảm 10%, vắng không phép ngày 25/01 (vẫn tính) → **B = 7**.

- Học phí: 120.000 × 7 = 840.000đ
- Giảm 10%: 84.000đ
- Tổng: 840.000 − 84.000 = **756.000đ**

### Ví dụ 5: Học bù sang tháng sau, đồng thời đổi giá

Lý 9, học thứ Ba và thứ Năm. Tháng 03/2027 giá 900.000đ, có 9 buổi. Tháng 04/2027 tăng lên 990.000đ, cũng có 9 buổi.
Em vắng có phép ngày 30/03 và học bù ngày 03/04; các buổi khác đi đủ.

**Phiếu tháng 3:** chưa học bù nên B = 8 → 900.000 × 8 ÷ 9 = **800.000đ**

**Phiếu tháng 4:**
- Học phí tháng 4: 990.000 × 9 ÷ 9 = 990.000đ
- Điều chỉnh tháng 3 theo giá cũ: 900.000 × 9 ÷ 9 − 800.000 = +100.000đ
- Tổng: **1.090.000đ**

Phiếu tháng 3 vẫn là 800.000đ dù giá đã tăng và học sinh đã học bù.

## 6. Bảng đối chiếu cho kiểm thử

Sprint 5 dùng bảng này làm dữ liệu cho kiểm thử tự động.

| VD | Kiểu | Đơn giá | N | B | Giảm giá | Điều chỉnh | Tổng phiếu |
|---|---|---|---|---|---|---|---|
| 1 | Tháng | 800.000 | 8 | 5 | 0 | 0 | **500.000** |
| 2 | Tháng | 1.000.000 | 13 | 12 | 0 | 0 | **923.000** |
| 3 | Buổi | 120.000 | 8 | 8 | 0 | 0 | **960.000** |
| 4 | Buổi | 120.000 | 8 | 7 | 84.000 | 0 | **756.000** |
| 5, tháng 3 | Tháng | 900.000 | 9 | 8 | 0 | 0 | **800.000** |
| 5, tháng 4 | Tháng | 990.000 | 9 | 9 | 0 | +100.000 | **1.090.000** |

## 7. Tiền chuyển khoản về phiếu nào?

Cổng thanh toán báo từng giao dịch vào tài khoản. Hệ thống tìm mã phiếu trong nội dung chuyển khoản, không phân biệt chữ hoa, dấu cách hay phần chữ ngân hàng tự thêm.

| Giao dịch | Hệ thống làm gì? |
|---|---|
| Có đúng một mã phiếu đã phát hành và đúng số tiền còn nợ | Ghi thu và tạo biên lai ngay |
| Có mã phiếu nhưng khác số tiền còn nợ | Chờ chủ đơn vị: ghi phần đó vào phiếu, chọn phiếu khác hoặc từ chối |
| Không có mã, hoặc có nhiều mã | Chờ chủ đơn vị chọn phiếu; gợi ý phiếu còn nợ đúng số tiền đó |
| Phiếu đã đóng đủ hoặc đã hủy | Chờ chủ đơn vị |
| Trùng số tiền với một lần chuyển khoản đã ghi tay cho phiếu đó | Chờ chủ đơn vị, vì có thể là cùng một khoản |
| Đã nhận giao dịch này rồi | Bỏ qua |
| Sai chữ ký | Từ chối, không lưu |

- Một giao dịch trả được cho nhiều phiếu, ví dụ phụ huynh chuyển một lần cho hai con. Phần còn lại vẫn chờ xử lý.
- Hủy khoản thu đến từ một giao dịch thì giao dịch đó quay lại trạng thái chờ.
- Từ chối phải ghi lý do và có thể lấy lại.
- Ngày thu là ngày tiền vào tài khoản, theo giờ Việt Nam.
- TutorHub chỉ đọc giao dịch, không giữ tiền. MVP dùng cổng thử với giao dịch giả; cổng thật được chọn sau.
