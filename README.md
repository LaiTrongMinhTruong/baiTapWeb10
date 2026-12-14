# Vaulta

**Vaulta** là nền tảng quản lý tài khoản, xác thực người dùng bằng JSON Web Token (JWT) và kiểm soát phiên đăng nhập đa thiết bị theo thời gian thực. Ứng dụng hỗ trợ xác thực email và khôi phục mật khẩu bằng mã OTP gửi qua SMTP, quản lý hồ sơ cá nhân kèm ảnh đại diện lưu trữ trên Cloudinary, xoay vòng và thu hồi phiên đăng nhập lưu trong cơ sở dữ liệu cùng khu vực quản trị tập trung.

---

## 1. Giao diện ứng dụng

| Đăng nhập (Desktop) | Đăng ký tài khoản |
|---|---|
| ![Đăng nhập](docs/screenshots/01-login.png) | ![Đăng ký](docs/screenshots/02-register.png) |

| Giao diện di động (375px) | Trang lỗi 404 thiết kế riêng |
|---|---|
| ![Mobile Login](docs/screenshots/09-mobile-login.png) | ![Error 404](docs/screenshots/08-error-404.png) |

---

## 2. Công nghệ & Kiến trúc

- **Ngôn ngữ & Framework:** Java 21, Spring Boot 3.4.5, Spring Security 6 (stateless), Spring Data JPA, Jakarta Bean Validation.
- **JWT:** `com.nimbusds:nimbus-jose-jwt` (khai báo trực tiếp trong `pom.xml`, thuật toán `HS256` với `MACSigner` / `MACVerifier`, `SignedJWT`, `JWTClaimsSet`). Không sử dụng `io.jsonwebtoken` (JJWT).
- **Cơ sở dữ liệu:** MySQL 8 (tự khởi tạo schema `baitapweb10` qua `createDatabaseIfNotExist=true` và `ddl-auto=update`), H2 in-memory cho profile `test`.
- **Giao diện:** Thymeleaf + CSS biến màu tự thiết kế + JavaScript thuần (`fetch`).
- **Tích hợp ngoài:** Jakarta Mail (SMTP gửi OTP thật), Cloudinary SDK (upload ảnh đại diện thật), Springdoc OpenAPI (`/swagger-ui.html`).

### Luồng xác thực, xoay vòng & thu hồi token

```mermaid
sequenceDiagram
    actor User as Trình duyệt
    participant API as Vaulta API (Spring Security)
    participant JWT as JwtService (Nimbus HS256)
    participant DB as MySQL (refresh_tokens & blacklist)

    User->>API: POST /auth/login (email, password)
    API->>DB: Lưu hash SHA-256 refresh token (family_id)
    API->>JWT: Ký Access Token (sub, uid, roles, jti, sid, exp)
    API-->>User: JSON { token, expiresIn, user } + Set-Cookie vaulta_rt (HttpOnly, SameSite=Strict, Path=/auth)

    User->>API: GET /users/me (Authorization: Bearer <accessToken>)
    API->>JWT: Verify chữ ký HS256, exp, iss, typ
    API->>DB: Kiểm tra jti không thuộc blacklist & family_id còn hoạt động
    API-->>User: 200 OK (UserProfileResponse)

    Note over User,API: Access token hết hạn hoặc tải lại trang (F5)
    User->>API: POST /auth/refresh (Cookie vaulta_rt + X-Requested-With)
    API->>DB: Kiểm tra token_hash chưa bị thu hồi & chưa hết hạn
    alt Token hợp lệ
        API->>DB: Đánh dấu token cũ ROTATED + tạo token mới cùng family_id
        API-->>User: Cặp Access Token + Cookie Refresh Token mới
    else Token đã bị thu hồi trước đó (Reuse Detected)
        API->>DB: Thu hồi toàn bộ chuỗi family_id (REUSE_DETECTED)
        API-->>User: 401 TOKEN_REVOKED + Xóa cookie
    end

    User->>API: POST /auth/logout (Bearer + Cookie)
    API->>DB: Revoke refresh token (LOGOUT) + thêm jti vào revoked_access_tokens
    API-->>User: 200 OK + Xóa cookie
```

---

## 3. Hướng dẫn cài đặt & Chạy ứng dụng

### Yêu cầu môi trường
- **JDK 21**
- **MySQL 8.x** đang chạy tại `localhost:3306`

### Bước 1: Tạo tệp cấu hình cục bộ
Sao chép tệp mẫu `src/main/resources/application-local.properties.example` thành `src/main/resources/application-local.properties` (tệp này nằm trong `.gitignore`, tuyệt đối không commit):

```bash
cp src/main/resources/application-local.properties.example src/main/resources/application-local.properties
```

Điền các thông số thực tế của bạn vào `src/main/resources/application-local.properties`:

| Khóa cấu hình | Mô tả |
|---|---|
| `spring.datasource.username` / `spring.datasource.password` | Tài khoản MySQL cục bộ (schema `baitapweb10` tự động tạo) |
| `security.jwt.secret-key` | Khóa bí mật HMAC tối thiểu 256-bit (32 byte, dạng hex/Base64/UTF-8) |
| `spring.mail.username` / `spring.mail.password` | Tài khoản SMTP & App Password để gửi email OTP thật |
| `app.cloudinary.cloud-name` / `api-key` / `api-secret` | Thông tin tài khoản Cloudinary để upload ảnh đại diện thật |

### Bước 2: Chạy ứng dụng
Profile mặc định là `local` (`spring.profiles.default=local`), chỉ cần chạy:

```bash
./mvnw spring-boot:run
```

### Đường dẫn truy cập
- Giao diện web: `http://localhost:8005`
- Tài liệu OpenAPI / Swagger UI: `http://localhost:8005/swagger-ui.html`

---

## 4. Tài khoản kiểm thử (Seed tự động khi khởi động)

| Vai trò | Email | Mật khẩu | Ghi chú |
|---|---|---|---|
| `ADMIN` | `admin@vaulta.vn` | `Admin@123456` | Quản trị viên, truy cập `/admin/users` và `/admin/tokens` |
| `USER` | `minh.anh@vaulta.vn` | `User@123456` | Tài khoản người dùng đã xác thực email |
| `USER` | `hoang.nam@vaulta.vn` | `User@123456` | Tài khoản người dùng đã xác thực email |
| `USER` | `quoc.bao@vaulta.vn` | `User@123456` | Tài khoản đang ở trạng thái **bị khóa** (kiểm thử HTTP 403 `ACCOUNT_LOCKED`) |

---

## 5. Danh sách API chính

| Method | Endpoint | Quyền | Mô tả |
|---|---|---|---|
| `POST` | `/auth/signup` | Public | Đăng ký tài khoản mới & gửi mã OTP 6 số qua SMTP |
| `POST` | `/auth/verify-otp` | Public | Xác thực email bằng mã OTP |
| `POST` | `/auth/resend-otp` | Public | Gửi lại mã OTP (cooldown 60 giây) |
| `POST` | `/auth/login` | Public | Đăng nhập, trả Access Token (JSON) & đặt Refresh Token (HttpOnly Cookie) |
| `POST` | `/auth/refresh` | Public (Cookie) | Xoay vòng Refresh Token & cấp Access Token mới (phát hiện tái sử dụng) |
| `POST` | `/auth/logout` | Public/Auth | Thu hồi Refresh Token hiện tại, blacklist `jti` Access Token, xóa cookie |
| `POST` | `/auth/logout-all` | Authenticated | Thu hồi toàn bộ Refresh Token của user & blacklist Access Token hiện tại |
| `POST` | `/auth/forgot-password` | Public | Gửi OTP khôi phục mật khẩu qua SMTP |
| `POST` | `/auth/reset-password` | Public | Xác minh OTP, đổi mật khẩu & thu hồi toàn bộ phiên cũ |
| `GET` | `/users/me` | Authenticated | Lấy thông tin người dùng đang đăng nhập |
| `GET` | `/users` | Authenticated | Lấy danh sách người dùng |
| `PUT` | `/users/me` | Authenticated | Cập nhật họ tên, số điện thoại |
| `POST` | `/users/me/avatar` | Authenticated | Upload ảnh đại diện lên Cloudinary (`multipart/form-data`, key `file`) |
| `POST` | `/users/me/change-password` | Authenticated | Đổi mật khẩu & tự động đóng mọi phiên đăng nhập |
| `GET` | `/api/sessions` | Authenticated | Danh sách thiết bị đang đăng nhập (đánh dấu phiên hiện tại) |
| `DELETE` | `/api/sessions/{id}` | Authenticated | Thu hồi phiên của thiết bị cụ thể (chỉ của chính mình) |
| `GET` | `/api/admin/stats` | `ADMIN` | Thống kê người dùng, phiên hoạt động, token thu hồi |
| `GET` | `/api/admin/users` | `ADMIN` | Danh sách người dùng có tìm kiếm & phân trang |
| `PATCH` | `/api/admin/users/{id}/lock` | `ADMIN` | Khóa / mở khóa tài khoản (khi khóa tự động thu hồi toàn bộ token) |
| `GET` | `/api/admin/tokens` | `ADMIN` | Danh sách refresh token trong DB (lọc theo từ khóa, trạng thái, phân trang) |
| `DELETE` | `/api/admin/tokens/{id}` | `ADMIN` | Thu hồi một refresh token cụ thể |
| `DELETE` | `/api/admin/users/{id}/tokens` | `ADMIN` | Thu hồi toàn bộ token đang hoạt động của một người dùng |

### Ví dụ `curl` nhanh

```bash
# 1. Đăng nhập và lưu HttpOnly cookie
curl -i -c cookies.txt -X POST http://localhost:8005/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"minh.anh@vaulta.vn","password":"User@123456"}'

# 2. Gọi /users/me với Access Token
curl http://localhost:8005/users/me \
  -H "Authorization: Bearer <ACCESS_TOKEN>"

# 3. Xoay vòng Refresh Token bằng cookie
curl -b cookies.txt -c cookies.txt -X POST http://localhost:8005/auth/refresh \
  -H "X-Requested-With: XMLHttpRequest"

# 4. Đăng xuất (thu hồi refresh token + blacklist jti access token)
curl -b cookies.txt -X POST http://localhost:8005/auth/logout \
  -H "Authorization: Bearer <ACCESS_TOKEN>" \
  -H "X-Requested-With: XMLHttpRequest"
```

---

## 6. Mô hình dữ liệu (ERD)

```mermaid
erDiagram
    users ||--o{ refresh_tokens : "has"
    users ||--o{ revoked_access_tokens : "has"

    users {
        bigint id PK
        varchar full_name
        varchar email UK
        varchar password
        varchar phone
        varchar avatar_url
        varchar role
        bit email_verified
        bit locked
        datetime created_at
        datetime updated_at
    }

    refresh_tokens {
        bigint id PK
        bigint user_id FK
        varchar token_hash UK
        varchar family_id
        datetime issued_at
        datetime expires_at
        datetime revoked_at
        varchar revoked_reason
        bigint replaced_by_id
        varchar ip_address
        varchar user_agent
        varchar device_label
        datetime last_used_at
    }

    revoked_access_tokens {
        bigint id PK
        varchar jti UK
        bigint user_id FK
        datetime expires_at
        datetime revoked_at
        varchar reason
    }

    otp_codes {
        bigint id PK
        varchar email
        varchar purpose
        varchar code_hash
        datetime expires_at
        int attempts
        datetime consumed_at
        datetime created_at
    }
```

---

## 7. Đối chiếu yêu cầu đề bài

### Yêu cầu 1 — Hoàn thành ví dụ bài giảng JWT (Slide 15–34)

| Bước slide | Nội dung | Tệp / Class / Endpoint tương ứng | Cách kiểm tra |
|---|---|---|---|
| 1 | Dependency JWT | `pom.xml` (`com.nimbusds:nimbus-jose-jwt:9.47`) | Đọc `pom.xml`, không còn `io.jsonwebtoken` |
| 2 | Entity `User implements UserDetails` | `entity/User.java`, `entity/Role.java` | Xem `User.java` (id, fullName, email unique, password, role, avatarUrl, locked, emailVerified, createdAt, updatedAt) |
| 3 | Models / DTOs | `dto/LoginResponse.java`, `dto/LoginUserModel.java`, `dto/RegisterUserModel.java` | Record kèm `@Valid` Bean Validation |
| 4 | Repository, `JwtService`, `AuthenticationService`, cấu hình port 8005 | `repository/UserRepository.java`, `service/JwtService.java`, `service/AuthenticationService.java`, `application.properties` | Chạy app ở `http://localhost:8005` |
| 5 | `ApplicationConfiguration` | `config/ApplicationConfiguration.java` | Bean `UserDetailsService`, `BCryptPasswordEncoder`, `AuthenticationManager`, `DaoAuthenticationProvider` |
| 6 | `JwtAuthenticationFilter` | `security/JwtAuthenticationFilter.java` | Đọc `Bearer`, verify Nimbus, kiểm tra blacklist `jti` & session `sid`, đẩy lỗi về `HandlerExceptionResolver` |
| 7 | `SecurityConfig` stateless | `config/SecurityConfig.java`, `security/SecurityErrorHandlers.java` | `STATELESS`, thêm `JwtAuthenticationFilter` trước `UsernamePasswordAuthenticationFilter` |
| 8 | REST APIs | `controller/AuthenticationController.java` (`POST /auth/signup`, `POST /auth/login`), `controller/UserController.java` (`GET /users/me`, `GET /users`) | Gọi qua Swagger UI hoặc `curl` |
| 9 | Kiểm thử luồng | `test/.../AuthAndTokenIntegrationTest.java`, `docs/TEST_REPORT.md` | Chạy `./mvnw clean verify` |
| 10a | Bảng Exception → HTTP (5 dòng) | `exception/GlobalExceptionHandler.java` | BadCredentials **401**, AccountStatus/Locked **403**, AccessDenied **403**, chữ ký sai **401**, hết hạn **401** |
| 10b | Giao diện gọi API bằng JS (`fetch`) | `controller/PageController.java`, `templates/**/*.html`, `static/js/*.js` | Mở trình duyệt tại `http://localhost:8005/login` |

### Yêu cầu 2 — Thay thế JJWT bằng Nimbus JOSE+JWT

| Hạng mục | Bằng chứng trong dự án |
|---|---|
| Dependency | `pom.xml`: sử dụng trực tiếp `com.nimbusds:nimbus-jose-jwt` (phiên bản `9.47`), không có bất kỳ dependency hay import `io.jsonwebtoken` nào |
| Ký & xác minh | `service/JwtService.java`: dùng `JWSHeader(JWSAlgorithm.HS256)`, `JWTClaimsSet`, `SignedJWT`, `MACSigner`, `MACVerifier`; tách rõ `InvalidTokenSignatureException` (401) và `TokenExpiredException` (401) |
| Unit test | `test/.../service/JwtServiceTest.java`: 7 test case kiểm chứng ký, xác minh, chữ ký sai, sửa payload, hết hạn, secret yếu |

### Yêu cầu 3 — Quản lý token trong cơ sở dữ liệu (Refresh & Revoke)

| Chức năng | Entity / Service / Endpoint | Kiểm tra trên giao diện / DB |
|---|---|---|
| Lưu Refresh Token (SHA-256) | `entity/RefreshToken.java`, `repository/RefreshTokenRepository.java`, `service/TokenManagementService.java` | Bảng `refresh_tokens` lưu `token_hash` (không lưu token thô), `family_id`, `device_label`, `ip_address` |
| Xoay vòng & phát hiện tái sử dụng | `POST /auth/refresh` → `TokenManagementService.rotateRefreshToken` | Token cũ chuyển `ROTATED` (`replaced_by_id`); dùng lại token cũ thu hồi cả family với `REUSE_DETECTED` |
| Logout & Blacklist `jti` | `entity/RevokedAccessToken.java`, `POST /auth/logout`, `POST /auth/logout-all` | Bảng `revoked_access_tokens`; `JwtAuthenticationFilter` chặn ngay với HTTP 401 `TOKEN_REVOKED` |
| Quản lý & thu hồi theo thiết bị | `controller/SessionController.java` (`GET /api/sessions`, `DELETE /api/sessions/{id}`) | Trang `/security` liệt kê thiết bị, đánh dấu phiên hiện tại, bấm "Đăng xuất thiết bị này" hoặc "Đăng xuất tất cả" |
| Quản trị viên quản lý user & token | `controller/AdminController.java`, `service/AdminService.java` (`/api/admin/users`, `/api/admin/tokens`) | Trang `/admin/users` (khóa/mở khóa tự động thu hồi token) và `/admin/tokens` (lọc trạng thái & thu hồi ngay) |
| Dọn bản ghi hết hạn | `service/TokenCleanupScheduler.java` (`@Scheduled`) | Tự động dọn định kỳ `refresh_tokens`, `revoked_access_tokens` và `otp_codes` đã hết hạn |

---

## 8. Hướng dẫn kiểm thử nhanh cho người chấm

1. **Chạy kiểm thử tự động:** `./mvnw clean verify` (12/12 test xanh, gồm 7 unit test Nimbus + 5 integration test toàn diện).
2. **Đăng ký & OTP thật:** Mở `/register`, đăng ký với email của bạn → kiểm tra hộp thư nhận mã OTP 6 số → nhập tại `/verify-otp` để kích hoạt.
3. **Đăng nhập & kiểm tra lưu trữ an toàn:** Đăng nhập tại `/login` bằng `minh.anh@vaulta.vn` / `User@123456`. Mở DevTools → Application: xác nhận `localStorage` và `sessionStorage` trống, cookie `vaulta_rt` có `HttpOnly`, `SameSite=Strict`, `Path=/auth`. Nhấn `F5` để thấy phiên tự khôi phục mượt mà qua `/auth/refresh`.
4. **Hồ sơ & Cloudinary:** Vào `/profile`, cập nhật thông tin và tải lên ảnh đại diện → ảnh hiển thị ngay với URL `https://res.cloudinary.com/...`.
5. **Quản lý phiên thiết bị:** Vào `/security`, kiểm tra thiết bị hiện tại; thử đăng nhập thêm ở cửa sổ ẩn danh để thấy 2 phiên và thu hồi phiên còn lại.
6. **Quản trị hệ thống:** Đăng xuất, đăng nhập bằng `admin@vaulta.vn` / `Admin@123456` → vào `/admin/users` (thử khóa/mở khóa tài khoản) và `/admin/tokens` (lọc theo trạng thái `ACTIVE`/`REVOKED`, thu hồi token).
7. **Chi tiết kết quả kiểm thử:** Xem thêm tại [docs/TEST_REPORT.md](docs/TEST_REPORT.md).

---

## 9. Ghi chú bảo mật

- **Mật khẩu & dữ liệu nhạy cảm:** Mật khẩu băm bằng `BCrypt`; mã OTP và refresh token chỉ lưu dưới dạng băm SHA-256; không ghi log token, mật khẩu hay mã OTP.
- **Chống XSS lưu trữ token:** Access token chỉ giữ trong biến bộ nhớ JavaScript (closure), không lưu vào `localStorage` hoặc `sessionStorage`. Refresh token lưu trong cookie `HttpOnly; SameSite=Strict; Path=/auth` (bật `Secure` khi triển khai HTTPS qua `security.jwt.cookie-secure=true`).
- **Chống CSRF cho endpoint dùng cookie:** Các endpoint `/auth/refresh` và `/auth/logout` kết hợp `SameSite=Strict`, header tùy chỉnh `X-Requested-With: XMLHttpRequest` và kiểm tra header `Origin` trùng khớp host/port (`CookieUtil.verifySameOriginForCookieEndpoint`).
- **Giới hạn tần suất (Rate Limiting):** `RateLimitService` giới hạn số lần đăng nhập sai theo cặp `email + IP` và `OtpService` giới hạn tối đa 5 lần nhập sai OTP, thời hạn 5 phút, cooldown gửi lại 60 giây.
- **Tách biệt bí mật:** Tệp `application-local.properties` nằm trong `.gitignore`; mã nguồn chỉ chứa `application-local.properties.example` với giá trị giả và báo lỗi cấu hình rõ ràng khi thiếu khóa bí mật.
