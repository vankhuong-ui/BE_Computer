# HK COMPUTER — Backend

Backend thương mại điện tử và dịch vụ hậu mãi cho Laptop, PC, màn hình và phụ kiện. Stack chính: **Java 21, Spring Boot 4.1, PostgreSQL (Neon), Redis (Upstash)**; kiến trúc **Modular Monolith** với kiểm chứng ranh giới module tự động.

- Website: <https://hk-computer.vercel.app>
- Tài liệu kỹ thuật chi tiết: [doc/README.md](./doc/README.md)
- Mô hình vận hành hiện tại: cố định **1 showroom chính tại 123 Thái Hà (`HN-THAIHA`)** trên nền schema bảo toàn bảng `branches` (dễ dàng mở rộng đa chi nhánh qua `MULTI_BRANCH_ENABLED=true`).

## Kiến trúc tổng quan

```mermaid
flowchart LR
    FE["Frontend (Vercel)<br/>HTML / Vanilla JS"] -->|HTTPS + JWT / HttpOnly Cookie| API["Spring Boot 4.1 API<br/>(Render)"]
    API --> AUTH["AUTH<br/>JWT, OAuth2, OTP, RateLimit"]
    API --> PRODUCT["PRODUCT<br/>Catalog, Inventory, Excel, Cache"]
    API --> ORDER["ORDER<br/>Cart, Checkout, VNPay, SePay"]
    API --> REVIEW["REVIEW<br/>Chatbot AI, Reviews, Warranty, Repair"]
    AUTH & PRODUCT & ORDER & REVIEW --> DB[("PostgreSQL / Neon<br/>Flyway V1–V25")]
    AUTH & REVIEW --> REDIS[("Redis / Upstash<br/>+ RAM Circuit Fallback")]
    REVIEW --> GROQ["Groq AI<br/>3-Model Fallback Chain"]
    ORDER --> PAY["SePay VietQR / VNPay<br/>+ Brevo Email"]
```

## Điểm nổi bật kỹ thuật & bảo mật

- **Kiến trúc Modular Monolith sạch:** 4 phân hệ (`AUTH`, `PRODUCT`, `ORDER`, `REVIEW`) giao tiếp qua Service contract, được kiểm chứng tự động bởi `ModuleBoundaryArchitectureTest`.
- **Xác thực & phân tách cổng:** Access Token JWT + Refresh Token trong cookie `HttpOnly`/`Secure`/`SameSite`, tách biệt hoàn toàn cổng đăng nhập Admin và Khách hàng (chặn Admin đăng nhập qua Google OAuth2 khách hàng), khóa `HttpMethod` ở tầng `SecurityConfig`.
- **Thanh toán & chống giả mạo:** Tích hợp **SePay VietQR Webhook** (so sánh API key bằng `MessageDigest.isEqual`, chống trùng `transactionId`) và **VNPay redirect + `/api/payment/verify`** (`HMAC-SHA512`; chưa triển khai IPN). Với đơn đã thanh toán, cùng transaction trả bản ghi cũ; transaction VNPay thành công khác được lưu `SUCCESS`/`DUPLICATE_PAYMENT` để đối soát, không gửi lại email/thông báo.
- **Chatbot AI Hybrid:** Endpoint public cho khách đăng nhập hoặc chưa đăng nhập; kết hợp local fast path chọn lọc, dữ liệu sản phẩm/cấu hình thật từ DB, chuỗi model Groq (`qwen/qwen3.8-27b` → `openai/gpt-oss-20b` → `qwen/qwen3-32b`), lịch sử 6 lượt theo `sessionId` trong Redis + fallback RAM, ước tính hiệu năng/FPS theo linh kiện thực và guardrail chống nhắc đối thủ/lộ tồn kho.
- **Chống spam & ổn định trên Free Tier:** Rate limit theo IP/session cho Chatbot, OTP, đăng nhập và đặt lịch sửa chữa (`POST /api/repairs`), có circuit-breaker fallback RAM khi Redis tạm gián đoạn.

## Tài liệu

- [Kiến trúc hệ thống](./doc/01-kien-truc-he-thong.md)
- [Cơ sở dữ liệu và Flyway V1–V25](./doc/02-co-so-du-lieu.md)
- [Xác thực tài khoản & Bảo mật JWT](./doc/flows/01-luong-xac-thuc-tai-khoan.md)
- [Giỏ hàng và đặt hàng một showroom](./doc/flows/02-luong-gio-hang-dat-hang-kho-mot-showroom.md)
- [Thanh toán SePay/VNPay](./doc/flows/03-luong-thanh-toan-sepay-vnpay.md)
- [Chatbot AI Hybrid](./doc/flows/04-luong-ai-chatbot-hybrid.md)
- [Bảo hành và đặt lịch sửa chữa](./doc/flows/05-luong-bao-hanh-dat-lich-sua-chua.md)
- [Đánh giá sản phẩm & Kiểm duyệt bình luận](./doc/flows/06-luong-danh-gia-kiem-duyet-binh-luan.md)
- [Địa chỉ nhận hàng, Hành chính 3 cấp & Định vị bản đồ](./doc/flows/07-luong-dia-chi-nhan-hang-va-dinh-vi-ban-do.md)

## Chạy local

1. Khởi chạy PostgreSQL và Redis (hoặc `docker compose up -d`).
2. Tạo `.env` từ cấu hình mẫu, chỉ điền thông tin môi trường local.
3. Chạy ứng dụng:

   ```powershell
   .\gradlew.bat bootRun
   ```

Chạy toàn bộ unit, contract & architecture tests:

```powershell
.\gradlew.bat test --no-daemon
```

Tài khoản demo chỉ dành cho local/demo (`APP_SEED_ENABLED=true` mặc định, có chốt kiểm tra nhanh một lần) và không dùng làm thông tin quản trị môi trường thật.
