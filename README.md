# HK COMPUTER — Backend

Backend thương mại điện tử và dịch vụ hậu mãi cho Laptop, PC, màn hình và phụ kiện. Stack chính: **Java 21, Spring Boot 4.1, PostgreSQL (Neon), Redis (Upstash)**; kiến trúc modular monolith.

- Website: <https://vankhuongdev.id.vn>
- Tài liệu kỹ thuật: [doc/README.md](./doc/README.md)
- Mô hình vận hành hiện tại: cố định **1 showroom chính tại 123 Thái Hà (`HN-THAIHA`)** trên nền schema bảo toàn bảng `branches` (dễ dàng bật mở rộng đa chi nhánh qua biến cấu hình `MULTI_BRANCH_ENABLED=true`).

## Tài liệu

- [Kiến trúc hệ thống](./doc/01-kien-truc-he-thong.md)
- [Cơ sở dữ liệu và Flyway V1–V24](./doc/02-co-so-du-lieu.md)
- [Xác thực tài khoản & Bảo mật JWT](./doc/flows/01-luong-xac-thuc-tai-khoan.md)
- [Giỏ hàng và đặt hàng một showroom](./doc/flows/02-luong-gio-hang-dat-hang-kho-mot-showroom.md)
- [Thanh toán SePay/VNPay](./doc/flows/03-luong-thanh-toan-sepay-vnpay.md)
- [Chatbot AI Hybrid](./doc/flows/04-luong-ai-chatbot-hybrid.md)
- [Bảo hành và đặt lịch sửa chữa](./doc/flows/05-luong-bao-hanh-dat-lich-sua-chua.md)
- [Đánh giá sản phẩm & Kiểm duyệt bình luận](./doc/flows/06-luong-danh-gia-kiem-duyet-binh-luan.md)
- [Địa chỉ nhận hàng, Hành chính 3 cấp & Định vị bản đồ](./doc/flows/07-luong-dia-chi-nhan-hang-va-dinh-vi-ban-do.md)

## Chạy local

1. Khởi chạy PostgreSQL và Redis theo cấu hình dự án.
2. Tạo `.env` từ cấu hình mẫu, chỉ điền thông tin môi trường local.
3. Chạy ứng dụng:

   ```powershell
   .\gradlew.bat bootRun
   ```

Chạy toàn bộ unit & architecture tests (71 tests):

```powershell
.\gradlew.bat test --no-daemon
```

Tài khoản demo chỉ dành cho local/demo (`APP_SEED_ENABLED=true` mặc định, có chốt kiểm tra nhanh một lần) và không dùng làm thông tin quản trị môi trường thật.
