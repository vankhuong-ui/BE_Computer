# HK COMPUTER — Backend

Backend thương mại điện tử và dịch vụ hậu mãi cho Laptop, PC, màn hình và phụ kiện. Stack chính: **Java 21, Spring Boot 4.1, PostgreSQL, Redis**; kiến trúc modular monolith.

- Website: <https://vankhuongdev.id.vn>
- Tài liệu kỹ thuật: [doc/README.md](./doc/README.md)
- Mô hình dữ liệu hiện tại: một showroom tại 123 Thái Hà và một kho thống nhất.

## Tài liệu

- [Kiến trúc hệ thống](./doc/01-kien-truc-he-thong.md)
- [Cơ sở dữ liệu và Flyway V1–V24](./doc/02-co-so-du-lieu.md)
- [Xác thực tài khoản](./doc/flows/01-luong-xac-thuc-tai-khoan.md)
- [Giỏ hàng và đặt hàng một showroom](./doc/flows/02-luong-gio-hang-dat-hang-kho-mot-showroom.md)
- [Thanh toán SePay/VNPay](./doc/flows/03-luong-thanh-toan-sepay-vnpay.md)
- [Chatbot](./doc/flows/04-luong-ai-chatbot-hybrid.md)
- [Bảo hành, sửa chữa và đánh giá](./doc/flows/05-luong-bao-hanh-dat-lich-sua-chua.md)

## Chạy local

1. Khởi chạy PostgreSQL và Redis theo cấu hình dự án.
2. Tạo `.env` từ `.env.example`, chỉ điền thông tin môi trường local.
3. Chạy ứng dụng:

   ```powershell
   .\gradlew.bat bootRun
   ```

Chạy test backend:

```powershell
.\gradlew.bat test
```

Tài khoản demo chỉ dành cho local/test và được điều khiển qua cấu hình seeder. Không dùng thông tin demo làm credential production.
