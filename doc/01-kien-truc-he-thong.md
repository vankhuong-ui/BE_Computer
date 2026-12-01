# 01. Kiến trúc hệ thống — HK COMPUTER

## 1. Sơ đồ tổng quan

```mermaid
flowchart LR
    Browser["Storefront & Admin<br/>FE_Computer"] -->|"HTTPS REST"| Security["Spring Security"]
    Browser <-->|"STOMP / SockJS"| WS["WebSocket<br/>/ws"]
    Security --> Auth["AUTH"]
    Security --> Product["PRODUCT"]
    Security --> Order["ORDER"]
    Security --> Review["REVIEW"]
    Auth & Product & Order & Review --> Common["common"]
    Auth & Product & Order & Review --> PostgreSQL[("PostgreSQL")]
    Auth & Order & Review --> Redis[("Redis")]
    Product --> Media["Media API"]
    Order --> Payments["SePay / VNPay"]
    Review --> Groq["Groq API"]
    Auth --> External["Brevo / Google OAuth2"]
    Order --> WS
```

Backend là một **modular monolith** Spring Boot. Các module dùng hợp đồng service để gọi nghiệp vụ chéo; controller không truy cập repository trực tiếp. Lược đồ hiện tại phục vụ một showroom và một kho thống nhất.

## 2. Ranh giới module

- **`AUTH`** — tài khoản, đăng nhập, OTP, refresh token, địa chỉ, thông báo và phân quyền.
- **`PRODUCT`** — sản phẩm, thương hiệu, danh mục, một bản ghi tồn kho cho mỗi sản phẩm, media và gallery ảnh.
- **`ORDER`** — giỏ hàng, đơn hàng, thanh toán, scheduler và dashboard quản trị.
- **`REVIEW`** — đánh giá, bảo hành, đặt lịch sửa chữa và chatbot.
- **`common`** — phản hồi API, kiểm tra dữ liệu, exception và tiện ích dùng chung.

Các quy tắc kiến trúc chính:

1. Controller là lớp HTTP mỏng; nghiệp vụ nằm trong service.
2. Service của module khác được gọi qua interface công khai, không truy cập repository chéo.
3. Tồn kho xác định theo sản phẩm, không theo chi nhánh. Đơn hàng chỉ chọn giao tận nơi hoặc nhận tại showroom.
4. Ảnh tải lên được cung cấp qua Media API; ảnh sản phẩm có thể lưu thành nhiều dòng trong `product_images`.

## 3. Tích hợp và vận hành

- **PostgreSQL** lưu dữ liệu nghiệp vụ, tệp media (`media_files`) và ảnh gallery (`product_images`).
- **Redis** hỗ trợ OTP, rate limit, giỏ hàng và lịch sử chatbot; dữ liệu lâu dài vẫn có bản lưu trong PostgreSQL khi nghiệp vụ yêu cầu.
- **SePay/VietQR và VNPay** xử lý thanh toán. WebSocket `/ws` phát sự kiện trạng thái thanh toán tại `/topic/payment/{orderId}`.
- **Groq** là nhà cung cấp LLM tùy cấu hình. Chatbot có phản hồi cục bộ dự phòng khi không có API key hoặc các model không khả dụng.
- **Brevo** gửi email; **Google OAuth2** hỗ trợ đăng nhập.

Không có API danh mục chi nhánh hoặc cơ chế fallback nhiều chi nhánh trong frontend hiện tại. Thông tin showroom được cấu hình tập trung ở frontend; tồn kho được đọc từ inventory thống nhất.

## 4. Nhóm API chính

| Nghiệp vụ | Prefix |
|---|---|
| Tài khoản và địa chỉ | `/api/account`, `/api/useraddresses` |
| Sản phẩm, danh mục, thương hiệu | `/api/products`, `/api/categories`, `/api/brands` |
| Tồn kho và media | `/api/inventory`, `/api/media` |
| Giỏ hàng và đơn hàng | `/api/cart`, `/api/orders` |
| Thanh toán và dashboard | `/api/payment`, `/api/admin/dashboard` |
| Chatbot, đánh giá, bảo hành, sửa chữa | `/api/chat`, `/api/reviews`, `/api/warranty`, `/api/repairs` |

Chi tiết request/response nên được xác nhận từ controller/DTO hiện hành khi thay đổi API; tài liệu này không thay thế hợp đồng OpenAPI.
