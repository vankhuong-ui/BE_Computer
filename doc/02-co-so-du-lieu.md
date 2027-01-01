# 02. Cơ sở dữ liệu — PostgreSQL và Flyway V1–V25

Schema được quản lý bằng Flyway (`V1`–`V25`). Theo các entity hiện hành, ứng dụng ánh xạ **18 bảng** (bảo toàn cả bảng `branches` và các khóa ngoại lịch sử). Migration `V23__single_store_media_and_schema_optimization.sql` vận hành theo nguyên tắc **Non-Destructive**: cố định hoạt động về chi nhánh chính `HN-THAIHA`, cộng dồn tồn kho các chi nhánh phụ về kho chính mà không xóa bảng hay cột nào, đồng thời bổ sung lưu trữ media cùng gallery nhiều ảnh. `V25` bổ sung ràng buộc duy nhất một phần cho giao dịch thanh toán, không tạo bảng mới.

## 1. Quan hệ dữ liệu chính

```mermaid
erDiagram
    account ||--o{ refresh_tokens : owns
    account ||--o{ user_addresses : stores
    account ||--o{ notifications : receives
    account ||--o{ cart : has
    account ||--o{ repair_bookings : creates
    account ||--o{ warranty_claims : submits
    brands ||--o{ products : brands
    categories ||--o{ products : categorizes
    branches ||--o{ inventory : stocks
    products ||--o{ inventory : stock
    products ||--o{ product_images : gallery
    products ||--o{ cart : selected
    user_addresses ||--o{ orders : delivery
    branches ||--o{ orders : pickup
    orders ||--|{ order_items : contains
    branches ||--o{ order_items : allocated
    products ||--o{ order_items : purchased
    orders ||--o{ payments : paid_by
    orders ||--o{ reviews : reviewed
    products ||--o{ reviews : receives
    orders ||--o{ warranty_claims : covered
    products ||--o{ warranty_claims : covered
```

`media_files` lưu độc lập nội dung tệp (`BYTEA`) và metadata; bảng này không cần quan hệ trực tiếp tới sản phẩm vì sản phẩm tham chiếu media bằng URL/đường dẫn.

## 2. Các bảng theo nghiệp vụ

| Nhóm | Bảng | Vai trò / ràng buộc chính |
|---|---|---|
| Tài khoản | `account`, `refresh_tokens`, `user_addresses`, `notifications` | Tài khoản, refresh token, địa chỉ giao hàng (tùy chọn tọa độ ghim bản đồ) và thông báo người dùng |
| Catalog | `brands`, `categories`, `products`, `product_images` | Thông tin catalog và gallery nhiều ảnh; `product_images` có thứ tự hiển thị |
| Tồn kho, chi nhánh & media | `branches`, `inventory`, `media_files` | Giữ bảng `branches` và khóa `uk_inventory_product_branch (product_id, branch_id)`, mặc định ghim 1 chi nhánh chính (`HN-THAIHA`) và khóa xóa vĩnh viễn để dễ mở rộng sau này. `media_files.data` lưu byte trong PostgreSQL |
| Mua hàng | `cart`, `orders`, `order_items`, `payments` | Giỏ hàng duy nhất theo cặp tài khoản/sản phẩm; đơn và các dòng hàng giữ khóa ngoại chi nhánh lịch sử và mặc định gắn về showroom chính |
| Hậu mãi | `warranty_claims`, `repair_bookings`, `reviews` | Yêu cầu bảo hành, lịch sửa chữa và đánh giá sản phẩm |

## 3. Các thay đổi schema quan trọng

- **V21** thêm thông báo; **V22** cho phép mật khẩu rỗng với tài khoản OAuth2 theo quy tắc đăng nhập.
- **V23** (Non-Destructive) giữ nguyên bảng `branches` và các cột `inventory.branch_id`, `orders.pickup_branch_id`, `order_items.branch_id`, `repair_bookings.branch_name`; đặt `active = TRUE` duy nhất cho showroom chính `HN-THAIHA` và cộng dồn tồn kho các chi nhánh phụ về kho chính.
- **V23** thêm `media_files`, `product_images` và `products.warranty_months`; đồng thời bổ sung ràng buộc tồn kho không âm và duy nhất sản phẩm trong giỏ hàng.
- **V24** thêm tọa độ vĩ độ/kinh độ tùy chọn (`ADD COLUMN IF NOT EXISTS`) cho `user_addresses`, có ràng buộc miền giá trị để lưu vị trí giao hàng được chọn trên bản đồ.
- **V25** tạo partial unique index `uq_payments_gateway_transaction_id` trên `(payment_gateway, transaction_id)`, bỏ qua `transaction_id IS NULL` và `'0'`. Migration kiểm tra dữ liệu trùng trước; nếu phát hiện trùng thì dừng và yêu cầu xử lý thủ công, không tự xóa dữ liệu.
- Với VNPay, cùng transaction đã lưu được trả lại thay vì tạo payment mới. Một transaction VNPay thành công khác trên đơn `COMPLETED` được lưu thành payment `SUCCESS` với `response_code = 'DUPLICATE_PAYMENT'` để đối soát; không đổi trạng thái/`paid_at` của đơn và không gửi lại email/thông báo.
- Khi cần mở rộng đa chi nhánh trong tương lai, chỉ cần bật cấu hình `MULTI_BRANCH_ENABLED=true` mà không phải migrate lại cấu trúc bảng.

## 4. Bảng thanh toán `payments`

| Cột | Kiểu theo migration | Ý nghĩa / ràng buộc |
|---|---|---|
| `id` | `BIGINT` identity, khóa chính | Định danh bản ghi thanh toán |
| `order_id` | `BIGINT NOT NULL`, FK tới `orders(id)` | Đơn hàng liên quan |
| `transaction_id` | `VARCHAR(255)`, nullable | Mã giao dịch từ cổng thanh toán |
| `payment_gateway` | `VARCHAR(50) NOT NULL` | Cổng thanh toán, ví dụ `SEPAY` hoặc `VNPAY` |
| `amount` | `DECIMAL(18,2) NOT NULL` | Số tiền giao dịch |
| `status` | `VARCHAR(20) NOT NULL` | Chỉ nhận `PENDING`, `SUCCESS`, `FAILED` |
| `response_code` | `VARCHAR(20)`, nullable | Mã kết quả; VNPay nhận giao dịch thành công khác trên đơn đã hoàn tất dùng `DUPLICATE_PAYMENT` |
| `created_at` | `TIMESTAMP`, nullable | Thời điểm ghi nhận |

`V25` tạo unique index một phần trên `(payment_gateway, transaction_id)` khi `transaction_id IS NOT NULL AND transaction_id <> '0'`. Khóa này chống lưu hai bản ghi cho cùng transaction trong cùng gateway; không biến `DUPLICATE_PAYMENT` thành một giá trị `status` mới — trạng thái vẫn là `SUCCESS`.

## 5. Migration an toàn

`V23` và `V24` không xóa bất kỳ bảng hoặc cột nào (Zero `DROP TABLE` / Zero `DROP COLUMN`), bảo toàn toàn bộ khóa ngoại lịch sử đơn hàng và tồn kho. `V25` chỉ tạo unique index và dừng an toàn nếu dữ liệu hiện có vi phạm tính duy nhất; không tự xóa hay sửa bản ghi. Trước khi triển khai trên môi trường dữ liệu thật:

1. Tạo nhanh một branch sao lưu trên Neon Console.
2. Kiểm tra khởi động ứng dụng để Flyway áp dụng tuần tự các migration chưa chạy, hiện gồm `V23`–`V25`.
3. Đối chiếu tồn kho tại showroom chính `HN-THAIHA`, dữ liệu `(payment_gateway, transaction_id)` và kiểm thử tạo đơn, thanh toán, upload media.

Không sửa migration đã chạy ở môi trường dùng chung; tạo migration mới cho các thay đổi tiếp theo.
