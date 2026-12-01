# HK COMPUTER — Tài liệu kỹ thuật

Tài liệu mô tả nền tảng bán lẻ Laptop, PC, màn hình và phụ kiện của HK COMPUTER. Hệ thống hiện vận hành theo mô hình **một showroom tại 123 Thái Hà, Hà Nội và một kho thống nhất**; frontend và backend không còn mô hình chọn hoặc phân bổ hàng theo chi nhánh.

## Tổng quan chức năng

- Catalog sản phẩm theo danh mục/nhãn hàng; tồn kho được quản lý một dòng cho mỗi sản phẩm.
- Đặt giao hàng toàn quốc hoặc nhận tại showroom.
- Giỏ hàng lưu PostgreSQL và có Redis hỗ trợ đồng bộ/đọc nhanh.
- Thanh toán SePay/VietQR, VNPay và COD; SePay có webhook, trạng thái thanh toán có thể đẩy qua WebSocket.
- Bảo hành điện tử, đặt lịch sửa chữa tại showroom hoặc tận nơi, đánh giá sản phẩm sau khi mua.
- Chatbot dùng dữ liệu sản phẩm/tồn kho, Groq khi có cấu hình và phản hồi dự phòng nội bộ khi không có hoặc lỗi model.
- Ảnh sản phẩm hỗ trợ gallery nhiều ảnh; tệp media được lưu trong PostgreSQL.

## Công nghệ và cấu trúc

| Tầng | Công nghệ / vai trò |
|---|---|
| Backend | Java 21, Spring Boot, Spring Security, Spring Data JPA, MapStruct; modular monolith gồm `AUTH`, `PRODUCT`, `ORDER`, `REVIEW` và `common` |
| Database | PostgreSQL, schema được quản lý bằng Flyway từ `V1` đến `V24` |
| Cache | Redis cho OTP, rate limit, hội thoại chatbot và hỗ trợ giỏ hàng |
| Frontend | `FE_Computer`: HTML, CSS design tokens, Vanilla ES Modules; không cần bundler |
| Tích hợp | Groq, SePay, VNPay, Brevo, Google OAuth2 |

## Tài liệu

- [01 — Kiến trúc hệ thống](./01-kien-truc-he-thong.md)
- [02 — Cơ sở dữ liệu](./02-co-so-du-lieu.md)
- [Luồng 01 — Xác thực tài khoản](./flows/01-luong-xac-thuc-tai-khoan.md)
- [Luồng 02 — Giỏ hàng và đặt hàng một showroom](./flows/02-luong-gio-hang-dat-hang-kho-mot-showroom.md)
- [Luồng 03 — SePay và VNPay](./flows/03-luong-thanh-toan-sepay-vnpay.md)
- [Luồng 04 — Chatbot](./flows/04-luong-ai-chatbot-hybrid.md)
- [Luồng 05 — Bảo hành, sửa chữa và đánh giá](./flows/05-luong-bao-hanh-dat-lich-sua-chua.md)
- [Frontend README](../../FE_Computer/README.md)

## Trạng thái và lưu ý vận hành

- `V23__single_store_media_and_schema_optimization.sql` là migration chuyển dữ liệu tồn kho đa chi nhánh cũ thành một tồn kho mỗi sản phẩm, bỏ các tham chiếu chi nhánh và thêm các bảng media/gallery. Trước khi áp dụng cần sao lưu và thử trên staging; không chạy trực tiếp trên production chưa được duyệt.
- `V24__add_delivery_address_coordinates.sql` bổ sung tọa độ tùy chọn cho sổ địa chỉ để lưu ghim giao hàng; cần chạy migration trước khi triển khai phiên bản backend mới.
- Các trang frontend hiện hướng tới một showroom; cần tiếp tục kiểm thử luồng API end-to-end cùng backend đang chạy trước khi phát hành.
- Review được công khai ngay sau khi tạo; phê bình và so sánh lịch sự được phép, trong khi xúc phạm và liên kết spam bị chặn. Kiểm duyệt AI tắt mặc định (`REVIEW_MODERATION_AI_ENABLED=false`); hệ thống hiện chưa có hàng chờ duyệt thủ công.
- Chạy kiểm thử frontend trong `FE_Computer` bằng `npm test`; backend dùng Gradle Wrapper: `.\gradlew.bat test`.
