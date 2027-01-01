# 01. Kiến trúc hệ thống — HK COMPUTER

## 1. Sơ đồ tổng quan

```mermaid
flowchart LR
    Browser["Storefront & Admin<br/>FE_Computer"] -->|"HTTPS REST (Bearer JWT)"| Security["Spring Security & JwtAuthenticationFilter"]
    Browser <-->|"STOMP / SockJS (Signal-only)"| WS["WebSocket<br/>/ws"]
    Security --> Auth["AUTH"]
    Security --> Product["PRODUCT"]
    Security --> Order["ORDER"]
    Security --> Review["REVIEW"]
    Auth & Product & Order & Review --> Common["common (SecurityUtils, BrevoEmailClient)"]
    Auth & Product & Order & Review --> PostgreSQL[("PostgreSQL (Neon)")]
    Auth & Order & Review --> Redis[("Redis (Upstash)")]
    Product --> Media["Media Storage API"]
    Order --> Payments["SePay / VNPay"]
    Review --> Groq["Groq API"]
    Auth --> External["Brevo / Google OAuth2"]
    Auth & Order --> WS
```

Backend là một **modular monolith** trên Spring Boot 4.1. Các module giao tiếp qua hợp đồng `Service` interface công khai; controller không bao giờ tiêm trực tiếp repository (được kiểm chứng tự động qua `ModuleBoundaryArchitectureTest`).

## 2. Ranh giới module & Quy tắc kiến trúc

- **`AUTH`** — tài khoản, đăng nhập, OTP, refresh token cookie, sổ địa chỉ (kèm tọa độ bản đồ), thông báo người dùng (`WebNotification`) và phân quyền.
- **`PRODUCT`** — sản phẩm, thương hiệu, danh mục, chi nhánh (`BranchService` ghim cố định 1 chi nhánh chính `HN-THAIHA`), tồn kho, nhập/xuất Excel, media và gallery ảnh.
- **`ORDER`** — giỏ hàng, đơn hàng, xuất Excel đơn hàng, thanh toán SePay và VNPay theo redirect + `/verify` (chưa có VNPay IPN), scheduler tự hủy đơn quá hạn và dashboard quản trị.
- **`REVIEW`** — đánh giá sản phẩm (kèm thống kê sao thực tế), bảo hành điện tử, đặt lịch sửa chữa và chatbot AI hybrid có local fast path chọn lọc; các truy vấn phức tạp mới gọi Groq.
- **`common`** — `ApiResponse`, `SecurityUtils`, `BrevoEmailClient`, `StoreConstants`, `PhoneValidator`, `GlobalExceptionHandler`, `HealthController`.

Các quy tắc kiến trúc & bảo mật cốt lõi:

1. **Định danh bắt buộc từ Access Token:** Mọi luồng nghiệp vụ đọc tài khoản hiện tại thông qua `SecurityUtils.requireCurrentAccount()` (trích từ `SecurityContextHolder` do `JwtAuthenticationFilter` xác thực chữ ký HMAC-SHA256 và đối chiếu chéo cả `gmail` lẫn `claim("id")` với bản ghi `Account` đang `enabled` trong DB). Không tin bất kỳ `accountId`/`id` nào gửi từ phía client.
2. **Stateless API sau Google OAuth2:** `OAuth2SuccessHandler` hủy ngay `HttpSession` tạm sau khi phát hành Access Token + `HttpOnly` Refresh Cookie, đảm bảo toàn bộ REST API về sau vận hành stateless đồng nhất.
3. **WebSocket chỉ phát tín hiệu (Signal-Only):** Các kênh STOMP `/topic/payment/{orderId}` và `/topic/notifications/user-{accountId}` chỉ phát tín hiệu thông báo trạng thái tối giản, không chứa dữ liệu nhạy cảm; Frontend nhận tín hiệu sẽ gọi REST API có đính kèm JWT để tải chi tiết.
4. **Cố định 1 chi nhánh không phá vỡ schema:** Mặc định `app.branch.multi-enabled=false` ghim mọi nghiệp vụ kho, đơn hàng và lịch sửa chữa về showroom chính `HN-THAIHA`, chặn xóa vật lý và chặn tắt chi nhánh chính; có thể bật mở rộng đa chi nhánh về sau chỉ bằng cấu hình.
5. **Ẩn số lượng tồn kho với khách hàng:** Các API public (`/api/products/**`, `/api/inventory/{id}/user`, `/api/chat`) chỉ trả trạng thái boolean `inStock` (`Còn hàng` / `Tạm hết hàng`) và ẩn `totalStock`/`soluong` khỏi khách; ngay cả thông báo lỗi khi đặt vượt tồn kho trong `InventoryServiceImpl` cũng không tiết lộ số máy còn lại. Chỉ tài khoản `ADMIN` và bước trừ kho nội bộ mới dùng số lượng thực tế.
6. **Tách cổng đăng nhập an toàn, khóa HTTP Method & Cache SWR nhẹ:** `LoginRequest` hỗ trợ trường `portal` (`CUSTOMER` / `ADMIN`) để chặn đăng nhập chéo cổng với thông báo 401 chung; `OAuth2SuccessHandler` chặn hoàn toàn tài khoản `ADMIN` đăng nhập qua cổng Google OAuth2 khách hàng (`/?error=oauth_portal_denied`); `SecurityConfig` khóa chặt từng public endpoint theo đúng `HttpMethod` (`GET` cho catalog, `POST` cho `/api/chat`, `/api/payment/sepay-webhook`, `/api/repairs`) và đã loại bỏ endpoint thừa `/api/online`. `CatalogReadCache` (Fresh 3 phút / Stale 30 phút, giới hạn 64 mục < 2MB RAM) phục vụ đọc catalog công khai tức thì tránh độ trễ đánh thức Neon và tự động `evictAll()` khi có thay đổi ghi.
7. **Chống spam, cấu hình đồng bộ & tối ưu vận hành Free Tier (Render 512MB):** Rate limit theo IP/session áp dụng cho Chatbot (60/phút/IP, 15/phút/session), đăng nhập, OTP và đặt lịch sửa chữa (`POST /api/repairs` — 5 yêu cầu/10 phút/IP). `RedisRateLimiterService` tích hợp circuit-breaker 60 giây tự fallback sang bộ nhớ RAM giới hạn khi Redis tạm gián đoạn. Danh sách CORS (REST/WebSocket) và thông số SePay được cấu hình đồng bộ qua `.env`; endpoint nhẹ `GET/HEAD /api/health` (`HealthController`) phản hồi `<10ms` không chạm DB/Redis để phục vụ healthcheck & cron giữ ấm Render 512MB mà không đánh thức Neon.
8. **Chatbot không yêu cầu đăng nhập:** `POST /api/chat` phục vụ cả khách chưa đăng nhập và khách đã đăng nhập; lịch sử dựa trên `sessionId` trong Redis, không phải lịch sử hội thoại gắn với tài khoản. Một số ý định đơn giản và thông tin nhanh về sản phẩm đang xem trả lời cục bộ; truy vấn hiệu năng, lọc giá, danh sách và cực trị giá vẫn gọi Groq khi được cấu hình.
9. **Đối soát thanh toán VNPay:** Cùng transaction VNPay đã lưu trả lại bản ghi hiện có. Nếu đơn đã `COMPLETED` nhưng nhận một transaction VNPay thành công khác, hệ thống lưu thêm payment `SUCCESS`/`DUPLICATE_PAYMENT` để đối soát, không đổi đơn hoặc `paidAt`, không gửi lại email/thông báo.

## 3. Nhóm API chính

| Nghiệp vụ | Prefix |
|---|---|
| Tài khoản, địa chỉ và thông báo | `/api/account`, `/api/useraddresses`, `/api/notifications` |
| Sản phẩm, danh mục, thương hiệu | `/api/products`, `/api/categories`, `/api/brands` |
| Chi nhánh, tồn kho và media | `/api/branches`, `/api/inventory`, `/api/media` |
| Giỏ hàng và đơn hàng | `/api/cart`, `/api/orders` |
| Thanh toán và dashboard quản trị | `/api/payment`, `/api/admin/dashboard` |
| Chatbot, đánh giá, bảo hành, sửa chữa | `/api/chat`, `/api/reviews`, `/api/warranty`, `/api/repairs` |
| Healthcheck & Cron giữ ấm | `/api/health` (`GET`, `HEAD`) |
