# Đưa TutorHub lên máy chủ

Một image Docker chứa cả trang web và API, nên mỗi nơi triển khai chỉ có một địa chỉ. Image tự lấy đúng phiên bản giao diện: mã commit của `tutorhub-frontend` ghi ở `FRONTEND_REF` trong [Dockerfile](../Dockerfile).

| Cách | Dùng khi | Chi phí |
|---|---|---|
| [A. Render](#a-render) | Demo cho mentor và người dùng thử | Miễn phí |
| [B. Máy chủ riêng](#b-máy-chủ-riêng) | Chạy lâu dài, gửi email thật | Tiền thuê máy chủ và tên miền |

Khóa bí mật chỉ nhập ở nơi triển khai. Repository chỉ có [deploy/.env.example](../deploy/.env.example) với các giá trị trống, và CI quét toàn bộ lịch sử Git để tìm khóa bị lộ.

## A. Render

[render.yaml](../render.yaml) mô tả sẵn ứng dụng và cơ sở dữ liệu. Nhánh `staging` luôn là sprint gần nhất đã qua CI.

1. Đăng nhập [Render](https://dashboard.render.com) bằng GitHub.
2. Chọn **New**, rồi **Blueprint**, rồi repository `tutorhub-backend` và nhánh `staging`.
3. Nhập ba giá trị Render hỏi. Mỗi mật khẩu dài ít nhất 12 ký tự và không dùng ở nơi khác.

   | Biến | Ý nghĩa |
   |---|---|
   | `APP_ADMIN_EMAIL`, `APP_ADMIN_PASSWORD` | Tài khoản quản trị hệ thống (SUPER_ADMIN) |
   | `APP_DEMO_PASSWORD` | Mật khẩu chung của các tài khoản mẫu, để gửi riêng cho người dùng thử |

4. Xác nhận và chờ lần dựng đầu tiên. Địa chỉ HTTPS hiện ở đầu trang của dịch vụ `tutorhub`.
5. [Kiểm tra](#kiểm-tra-sau-khi-triển-khai) địa chỉ đó.

Giới hạn của gói miễn phí:

- Ứng dụng ngủ sau 15 phút không có người dùng. Người vào đầu tiên phải chờ ứng dụng khởi động lại, nên hãy mở trang trước giờ demo vài phút.
- Cơ sở dữ liệu hết hạn sau 30 ngày kể từ khi tạo và không có sao lưu.
- Ổ đĩa trống lại sau mỗi lần khởi động. Vì vậy blueprint đặt `APP_FILES_STORE=database`: tệp tải lên nằm trong cơ sở dữ liệu và tính vào dung lượng của nó.
- Không gửi được email qua cổng 587. Blueprint đặt `APP_MAIL_MODE=log`: email, kể cả liên kết xác minh, chỉ in trong mục **Logs**. Cách này chỉ dành cho demo. Để gửi thật, dùng dịch vụ email có cổng 2525, đặt `APP_MAIL_MODE=smtp` và nhập `APP_MAIL_FROM` cùng các biến `SMTP_*`.

## B. Máy chủ riêng

Cần một máy chủ Linux có Docker, mở cổng 80 và 443, và một tên miền đã trỏ về máy chủ đó.

```bash
git clone --branch staging https://github.com/khanhlinh107/tutorhub-backend.git
cd tutorhub-backend/deploy
cp .env.example .env     # rồi điền các giá trị, xem chú thích trong tệp
docker compose up -d --build
```

[deploy/compose.yaml](../deploy/compose.yaml) chạy PostgreSQL, ứng dụng và Caddy. Caddy tự xin và gia hạn chứng chỉ HTTPS cho `DOMAIN`. PostgreSQL và cổng 8080 của ứng dụng không mở ra ngoài. Tệp tải lên nằm trong volume `files`, tách khỏi trang web, nên không ai mở được nếu không qua kiểm tra quyền của API.

Lên phiên bản mới: sao lưu, `git pull`, rồi `docker compose up -d --build`.

## Kiểm tra sau khi triển khai

Chạy từ máy bất kỳ có Node 20 trở lên:

```bash
APP_DEMO_PASSWORD='mật khẩu mẫu' node deploy/smoke-test.mjs https://địa-chỉ
```

Script kiểm tra HTTPS, trang web và các địa chỉ nội bộ không được mở, rồi đăng nhập vào trung tâm mẫu và đi hết luồng tạo lớp, ghi danh, xếp lịch, điểm danh, tải tài liệu lên và kiểm tra người ngoài lớp không tải được. Nó để lại một lớp đã đóng tên "Kiểm tra …", một học sinh và một tài liệu.

## Sao lưu và khôi phục

Trong thư mục `deploy` trên máy chủ riêng:

```bash
# Sao lưu cơ sở dữ liệu trước, rồi tới các tệp đã tải lên
docker compose exec -T db pg_dump -U tutorhub -Fc tutorhub > tutorhub-$(date +%F).dump
docker compose exec -T app tar -C data/files -cf - . > tutorhub-files-$(date +%F).tar

# Khôi phục: thay toàn bộ dữ liệu hiện tại bằng bản sao lưu
docker compose stop app
docker compose exec -T db pg_restore -U tutorhub -d tutorhub --clean --if-exists < tutorhub-2027-01-22.dump
docker compose start app
docker compose exec -T app tar -C data/files -xf - < tutorhub-files-2027-01-22.tar
```

Hai tệp sao lưu đi cùng nhau: thiếu tệp thứ hai thì bài nộp và tài liệu còn tên nhưng không mở được. Chúng chứa dữ liệu cá nhân, nên hãy cất ở nơi khác máy chủ và giới hạn người mở được. CI chạy đúng các lệnh này trong mỗi lần kiểm tra.

## Quay lại bản trước

- **Render:** mở dịch vụ `tutorhub`, chọn lần triển khai trước và **Rollback**.
- **Máy chủ riêng:** `git checkout <commit cũ>` rồi `docker compose up -d --build`.

Migration chỉ chạy tới, không chạy lùi. Nếu bản mới có thêm tệp trong `src/main/resources/db/migration`, hãy khôi phục cả bản sao lưu lấy trước khi nâng cấp.
