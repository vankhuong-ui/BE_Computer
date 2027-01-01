# HK COMPUTER — Tài liệu kỹ thuật

Tài liệu mô tả nền tảng bán lẻ Laptop, PC, màn hình và phụ kiện của HK COMPUTER. Hệ thống hiện vận hành theo mô hình **một showroom chính tại 123 Thái Hà, Hà Nội (`HN-THAIHA`)** ở cả giao diện khách hàng lẫn quản trị, đồng thời **bảo toàn nguyên vẹn bảng `branches` và các khóa ngoại lịch sử trong PostgreSQL** để an toàn tuyệt đối khi triển khai và sẵn sàng mở rộng đa chi nhánh khi cần (`MULTI_BRANCH_ENABLED=true`).

## Tổng quan chức năng

- Catalog sản phẩm phân trang từ DB theo nhóm ngành (`LAPTOP`, `PC`, `ACCESSORY`), danh mục, thương hiệu, khoảng giá và bộ lọc đánh giá (`review_filter`); hỗ trợ nhập/xuất Excel (`.xlsx`), ẩn số lượng tồn kho với khách (chỉ trả `inStock`) và tăng tốc bằng `CatalogReadCache` (SWR Fresh 3 phút / Stale 30 phút, tự xóa khi ghi).
- Quản lý tồn kho tập trung tại showroom chính `HN-THAIHA` (khóa xóa vĩnh viễn chi nhánh và chặn vô hiệu hóa chi nhánh trụ sở chính).
- Đặt giao hàng toàn quốc (tích hợp chọn 63 Tỉnh/Quận/Phường Việt Nam, định vị GPS 1 chạm và ghim tọa độ trên bản đồ Leaflet/OpenStreetMap) hoặc nhận trực tiếp tại showroom.
- Giỏ hàng lưu bền vững trên PostgreSQL kết hợp Redis tăng tốc đọc/đồng bộ.
- Thanh toán trực tuyến SePay/VietQR (Webhook fail-closed + tín hiệu WebSocket thời gian thực) và VNPay (`HMAC-SHA512`), gửi email xác nhận đặt hàng & kích hoạt mã Serial bảo hành đầy đủ theo số lượng mua qua Brevo HTTP API.
- Thông báo người dùng & quản trị lưu DB (`notifications`) kèm chuông thông báo thời gian thực qua WebSocket (tự động chuyển sang Bottom Sheet trên Mobile).
- Bảo hành điện tử theo Serial từng máy, đặt lịch sửa chữa tại cửa hàng hoặc tận nơi, đánh giá sản phẩm đã mua có hiển thị tên người gửi, bộ kiểm duyệt 2 lớp, khách tự xóa bình luận của mình & Admin lọc/xóa vi phạm.
- Chatbot AI Hybrid kết hợp dữ liệu sản phẩm (chỉ trả trạng thái `Còn hàng`/`Tạm hết hàng`, ẩn số lượng tồn kho), local fast path cho một số ý định đơn giản, ngữ cảnh sản phẩm đang xem (`productId` + Redis), bộ phân tích hồ sơ phần cứng đa nhu cầu (`ChatbotPerformanceAdvisor`), chuỗi model Groq và câu trả lời dự phòng nội bộ. Chatbot dùng được cả khi chưa đăng nhập; lịch sử gắn với `sessionId`, không gắn với tài khoản.
- VNPay dùng luồng redirect trình duyệt về frontend rồi gọi `/api/payment/verify`; **chưa triển khai IPN**. Transaction trùng đã lưu được trả lại; transaction thành công khác trên đơn đã hoàn tất được ghi nhận `SUCCESS`/`DUPLICATE_PAYMENT` để đối soát mà không thay đổi đơn hoặc gửi lại thông báo.
- Ảnh sản phẩm hỗ trợ tải trực tiếp từ máy tính & gallery nhiều ảnh lưu bền vững trong PostgreSQL (`media_files`, `product_images`), trả HTTP `404` chuẩn khi tệp không tồn tại.

## Công nghệ và cấu trúc

| Tầng | Công nghệ / vai trò |
|---|---|
| Backend | Java 21, Spring Boot 4.1, Spring Security, Spring Data JPA, MapStruct, Apache POI; modular monolith gồm `AUTH`, `PRODUCT`, `ORDER`, `REVIEW` và `common` |
| Database | PostgreSQL (Neon), schema quản lý bằng Flyway từ `V1` đến `V25` (18 bảng nghiệp vụ ánh xạ Entity) |
| Cache | Redis (Upstash) + RAM Circuit Fallback (60s) cho OTP, rate limit đăng nhập/OTP/chatbot/đặt lịch sửa chữa, hội thoại 6 lượt & sản phẩm đang xem; kết hợp `CatalogReadCache` in-memory SWR (< 2MB RAM) cho catalog công khai |
| Local Dev | `docker-compose.yml` chạy nhanh PostgreSQL 16 + Redis 7 cục bộ kèm `.env.docker.example` |
| Frontend | `FE_Computer`: HTML5, CSS design tokens, Vanilla ES Modules; triển khai tĩnh trên Vercel |
| Tích hợp | Groq AI, SePay VietQR, VNPay, Brevo Transactional Email API, Google OAuth2 |

## Danh mục tài liệu

- [01 — Kiến trúc hệ thống](./01-kien-truc-he-thong.md)
- [02 — Cơ sở dữ liệu (Flyway V1–V25)](./02-co-so-du-lieu.md)
- [Luồng 01 — Xác thực tài khoản & Bảo mật Access Token](./flows/01-luong-xac-thuc-tai-khoan.md)
- [Luồng 02 — Giỏ hàng và đặt hàng một showroom](./flows/02-luong-gio-hang-dat-hang-kho-mot-showroom.md)
- [Luồng 03 — Thanh toán SePay và VNPay](./flows/03-luong-thanh-toan-sepay-vnpay.md)
- [Luồng 04 — Chatbot AI Hybrid](./flows/04-luong-ai-chatbot-hybrid.md)
- [Luồng 05 — Bảo hành và đặt lịch sửa chữa](./flows/05-luong-bao-hanh-dat-lich-sua-chua.md)
- [Luồng 06 — Đánh giá sản phẩm & Kiểm duyệt bình luận 2 lớp](./flows/06-luong-danh-gia-kiem-duyet-binh-luan.md)
- [Luồng 07 — Địa chỉ nhận hàng, Hành chính 3 cấp & Định vị bản đồ](./flows/07-luong-dia-chi-nhan-hang-va-dinh-vi-ban-do.md)
- [Đánh giá AI Chatbot (bộ dữ liệu 80 câu; kết quả trên 60 câu Held-out)](./ai-eval/ket-qua-thuc-nghiem.md) · [Danh sách 80 câu test](./ai-eval/danh-sach-cau-hoi-test.md)
- [Frontend README](../../FE_Computer/README.md)

## Trạng thái và lưu ý vận hành

- `V23__single_store_media_and_schema_optimization.sql` là migration **Non-Destructive** (không `DROP TABLE`, không `DROP COLUMN`): kích hoạt duy nhất chi nhánh chính `HN-THAIHA`, cộng dồn tồn kho các chi nhánh phụ về kho chính, đồng thời tạo bảng `media_files`, `product_images` và cột `products.warranty_months`.
- `V24__add_delivery_address_coordinates.sql` bổ sung `ADD COLUMN IF NOT EXISTS` cho tọa độ `latitude`/`longitude` của sổ địa chỉ giao hàng.
- `V25__add_payments_gateway_txn_unique_index.sql` chống ghi payment trùng theo `(payment_gateway, transaction_id)`; không xóa dữ liệu cũ và dừng nếu phát hiện bản ghi vi phạm.
- Tối ưu vận hành Render 512MB & cấu hình môi trường: tinh chỉnh JVM startup, bổ sung `GET/HEAD /api/health` (`HealthController`, không chạm DB/Redis) cho healthcheck/cron giữ ấm, đồng bộ cấu hình CORS/WebSocket/SePay qua `.env` và ẩn số lượng tồn kho cả trong thông báo lỗi đặt hàng.
- Kiểm thử tự động: chạy `.\gradlew.bat test --no-daemon` trong `BE_Computer` và `npm test` trong `FE_Computer`. Benchmark AI gọi Groq chỉ chạy khi bật `RUN_AI_EVAL=true`; không bật biến này khi cần chạy test không gọi dịch vụ AI bên ngoài.
