# Báo cáo kiểm thử — Vaulta

Ngày kiểm thử: 2026-12-17  
Môi trường: JDK 21, Spring Boot 3.4.5, Spring Security 6, MySQL 8 (`baitapweb10`), cổng `8005`, Chrome DevTools trực tiếp (kèm hộp thư Gmail thật).

---

## 1. Kiểm thử tự động (`./mvnw clean verify`)

Kết quả: **BUILD SUCCESS — 12/12 bài test vượt qua (0 lỗi, 0 bỏ qua).**

| Bộ test | Số test | Nội dung kiểm chứng | Kết quả |
|---|---|---|---|
| `JwtServiceTest` | 7 | Ký & xác minh Nimbus HS256 (`jti`, `sub`, `iss`, `typ`, `roles`, `sid`); từ chối chữ ký sai, payload bị sửa, token hết hạn, định dạng sai, secret yếu (< 256-bit) | Đạt |
| `AuthAndTokenIntegrationTest` | 5 | Đăng ký → OTP → Đăng nhập → `/users/me`, `/users`; đủ 5 dòng bảng exception (401/403); xoay vòng refresh token + phát hiện tái sử dụng (`REUSE_DETECTED`); logout blacklist `jti`; admin khóa user & thu hồi token ngay lập tức | Đạt |

---

## 2. Kiểm thử trực tiếp trên ứng dụng chạy thật (`http://localhost:8005`)

### A. Khởi động & Cơ sở dữ liệu
- `./mvnw clean verify` xanh, đóng gói `baitapweb10-1.0.0.jar` thành công.
- `./mvnw spring-boot:run` khởi động trong ~7.8 giây ở cổng `8005`, tự tạo schema MySQL `baitapweb10` với 4 bảng: `users`, `refresh_tokens`, `revoked_access_tokens`, `otp_codes`.
- `DataSeeder` tạo thành công 4 tài khoản mẫu (1 `ADMIN`, 2 `USER` hoạt động, 1 `USER` bị khóa), idempotent khi khởi động lại.

### B. Đăng ký & OTP qua SMTP thật
- Gửi `POST /auth/signup` tới email thật → trả `HTTP 201`, gửi email HTML OTP thành công qua SMTP.
- Kiểm tra bảng `otp_codes`: lưu mã dưới dạng băm SHA-256 (`code_hash`), thời hạn 5 phút, `attempts = 0`, `consumed_at = NULL`.

### C. Đăng nhập, JWT (Nimbus) & Bảng Exception (Slide 30)
- Sai mật khẩu → `HTTP 401` (`INVALID_CREDENTIALS`).
- Tài khoản bị khóa (`quoc.bao@vaulta.vn`) → `HTTP 403` (`ACCOUNT_LOCKED`).
- `USER` gọi `/api/admin/users` → `HTTP 403` (`ACCESS_DENIED`).
- Sửa 3 ký tự cuối của JWT → `HTTP 401` (`INVALID_TOKEN_SIGNATURE`).
- JWT hết hạn → `HTTP 401` (`TOKEN_EXPIRED`).
- Decode JWT trả về từ `/auth/login`:
  - Header: `{"typ": "JWT", "alg": "HS256"}`
  - Payload: chứa đầy đủ `sub`, `uid`, `roles`, `iss`, `typ: "access"`, `iat`, `exp`, `jti` (UUID), `sid` (familyId).
- Cookie refresh token `vaulta_rt` có đầy đủ cờ `HttpOnly; SameSite=Strict; Path=/auth`.
- Frontend (`static/js/api.js`) chỉ giữ `accessToken` trong biến closure bộ nhớ JS, không ghi vào `localStorage` hay `sessionStorage`.

### D. Quản lý Refresh Token & Revoke trong DB
- **Rotation**: Gọi `POST /auth/refresh` cấp cặp access/refresh mới; bản ghi cũ trong `refresh_tokens` cập nhật `revoked_reason = ROTATED` và `replaced_by_id = 2`.
- **Reuse detection**: Gửi lại cookie refresh cũ đã xoay vòng → trả `HTTP 401` (`TOKEN_REVOKED`) và thu hồi toàn bộ chuỗi cùng `family_id` với lý do `REUSE_DETECTED`.
- **Logout & Blacklist `jti`**: Gọi `POST /auth/logout` → bản ghi `refresh_tokens` cập nhật `revoked_reason = LOGOUT`, `jti` của access token được ghi vào `revoked_access_tokens` (`reason = LOGOUT`). Dùng lại access token đó để gọi `/users/me` → bị từ chối ngay với `HTTP 401` (`TOKEN_REVOKED`).
- **Session theo thiết bị**: `GET /api/sessions` trả danh sách thiết bị đang đăng nhập và đánh dấu `"current": true`.

### E. Hồ sơ & Upload ảnh đại diện lên Cloudinary thật
- Gọi `POST /users/me/avatar` với tệp ảnh PNG hợp lệ → `HTTP 200`, ảnh được tải lên Cloudinary thật với URL `https://res.cloudinary.com/.../vaulta/avatars/user_2_*.png` và lưu vào cột `avatar_url` trong bảng `users`.

### F. Kiểm tra giao diện & Ảnh chụp màn hình
- Toàn bộ 15 đường dẫn trang web (`/login`, `/register`, `/verify-otp`, `/forgot-password`, `/reset-password`, `/`, `/profile`, `/security`, `/admin/users`, `/admin/tokens`, `/error/401`, `/error/403`, `/error/404`, `/error/500`, `/swagger-ui/index.html`) đều phản hồi `HTTP 200`.
- Ảnh chụp màn hình bằng Chrome headless (desktop `1440x900` và mobile `375x812`) lưu tại `docs/screenshots/`:
  - `01-login.png` — Trang đăng nhập (desktop)
  - `02-register.png` — Trang đăng ký (desktop)
  - `03-forgot-password.png` — Trang khôi phục mật khẩu
  - `08-error-404.png` — Trang lỗi 404 thiết kế riêng
  - `09-mobile-login.png` — Giao diện di động (`375x812`)
- **Kết quả kiểm thử tương tác trực tiếp trên Chrome (2026-12-17):**
  - **Mục B (Đăng ký & OTP Gmail thật):** Đã kiểm thử form `/register` (validation sai email/mật khẩu yếu/không khớp), đăng ký email thật nhận OTP 6 số (`189711`) tại Gmail với email HTML tiếng Việt có dấu, thử nhập sai OTP báo còn 4 lần thử, nhập đúng OTP kích hoạt thành công, đăng ký trùng email trả HTTP 409.
  - **Mục E (Quên mật khẩu):** Gửi OTP khôi phục về Gmail (`715158`), đặt mật khẩu mới thành công, mật khẩu cũ bị từ chối, đăng nhập mật khẩu mới thành công, dùng lại OTP đã tiêu thụ bị từ chối (HTTP 400).
  - **Mục C & D (Đăng nhập, JWT, Refresh/Revoke, Admin):** Kiểm thử đủ lỗi 401 (sai mật khẩu), 403 (tài khoản khóa & chưa xác thực), cookie `vaulta_rt` (`HttpOnly; SameSite=Strict; Path=/auth`), xoay vòng khi tải lại trang (F5), từ chối JWT bị sửa 1 ký tự (401), phát hiện tái sử dụng (`REUSE_DETECTED`), thu hồi phiên thiết bị thứ 2 (`DELETE /api/sessions/{id}`), `POST /auth/logout-all`, `POST /auth/logout` blacklist `jti`, và quản trị `/admin/users` (tìm kiếm, khóa/mở khóa), `/admin/tokens` (lọc trạng thái, thu hồi token). Kiểm tra trực tiếp MySQL xác nhận đầy đủ các trạng thái trong `refresh_tokens` và `revoked_access_tokens`.
  - **Mục F (Hồ sơ & Cloudinary):** Cập nhật SĐT trên `/profile` lưu thành công; từ chối tệp không phải ảnh (`PLAN.md` → HTTP 400 `INVALID_FILE_TYPE`); upload PNG thật trả HTTP 200 với URL Cloudinary `https://res.cloudinary.com/.../vaulta/avatars/user_2_*.png` hiển thị đồng bộ ở `/profile` và navbar.
  - **Mục G (Giao diện 3 kích thước & trang lỗi):** Kiểm tra trực quan Desktop (`1440x900`), Tablet (`768x1024`), Mobile (`375x812`) trên `/`, `/profile`, `/security`, `/login`, `/register` — không vỡ layout, không tràn ngang, không placeholder/chữ thừa; các trang `/error/401`, `/error/403`, `/error/404` hiển thị đẹp.
  - **Các lỗi nhỏ phát hiện trong quá trình kiểm thử đã được sửa và kiểm chứng lại (PASS):**
    1. Bổ sung `static/favicon.ico` và xử lý `NoResourceFoundException` (404) trong `GlobalExceptionHandler` → `GET /favicon.ico` trả **HTTP 200**, không còn lỗi 500 trên Console/Network.
    2. Cập nhật `SecurityErrorHandlers` để yêu cầu HTML tới đường dẫn không tồn tại (vd `/khong-ton-tai`) chuyển hướng sang trang thiết kế riêng `/error/404` (giữ nguyên JSON 401 cho các endpoint API).
    3. Cập nhật `static/js/admin-tokens.js` tự động xóa phiên và chuyển về `/login` ngay khi Admin tự thu hồi phiên hiện tại của chính mình.
