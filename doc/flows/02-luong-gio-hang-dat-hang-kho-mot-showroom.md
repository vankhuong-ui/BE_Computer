# Luồng 02 — Giỏ hàng, tồn kho và đặt hàng một showroom

Tài liệu này mô tả giỏ hàng PostgreSQL/Redis và luồng đặt hàng theo mô hình hiện tại: **một showroom, một kho thống nhất**. Không có lựa chọn kho/chi nhánh hoặc phân bổ hàng theo tỉnh thành.

## 1. Thành phần

- Giỏ hàng: `CartController`, `CartServiceImpl`, `RedisCartServiceImpl`.
- Tồn kho: `InventoryController`, `InventoryServiceImpl`; mỗi sản phẩm có một bản ghi inventory.
- Đơn hàng: `OrderController`, `OrdersServiceImpl`, `OrderExpirationScheduler`.
- Giao diện: `cart.html`, `checkout.html`, `order.html`, `admin-inventory.html`, `admin-orders.html`.

## 2. Giỏ hàng

- PostgreSQL lưu bền vững từng sản phẩm và số lượng theo tài khoản; Redis hỗ trợ truy cập nhanh.
- Khi Redis thiếu dữ liệu, backend có thể khôi phục từ PostgreSQL theo triển khai của `RedisCartServiceImpl`.
- Schema V23 duy nhất hóa sản phẩm trong giỏ theo `(account_id, product_id)` và yêu cầu `quality > 0`.

## 3. Tạo đơn

```mermaid
flowchart TD
    A["Khách xem giỏ và chọn giao nhận"] --> B{"Hình thức nhận?"}
    B -->|"HOME_DELIVERY"| C["Kiểm tra địa chỉ và thông tin người nhận"]
    B -->|"STORE_PICKUP"| D["Nhận tại showroom HK COMPUTER, 123 Thái Hà"]
    C & D --> E["Kiểm tra tồn kho thống nhất cho từng sản phẩm"]
    E -->|"Thiếu hàng"| F["Từ chối tạo đơn, giữ nguyên giỏ"]
    E -->|"Đủ hàng"| G["Trừ tồn kho và lưu Orders/OrderItems trong transaction"]
    G --> H["Xóa các sản phẩm đã đặt khỏi giỏ"]
    H --> I["Chọn SePay/VietQR, VNPay hoặc COD theo cấu hình"]
```

`STORE_PICKUP` chỉ biểu thị nhận hàng tại showroom duy nhất; request và entity không mang `pickupBranchId`. `OrderItem` cũng không lưu `branch_id`. Nếu kiểm tra tồn kho hoặc ghi đơn thất bại, transaction phải rollback để không tạo đơn/giảm kho dở dang.

## 4. Hủy đơn và hoàn kho

Đơn chưa thanh toán có thể bị khách/Admin hủy hoặc được xử lý bởi `OrderExpirationScheduler`. Khi chuyển trạng thái cần bảo đảm không hoàn kho lặp; số lượng được trả lại cho inventory của từng sản phẩm trong đơn. Thời hạn và lịch chạy cần được đối chiếu với cấu hình hiện hành khi thay đổi scheduler.

## 5. Quản lý kho

Admin nhập và điều chỉnh tồn tại một kho thống nhất. Không còn nghiệp vụ chọn chi nhánh, chuyển kho liên chi nhánh hoặc báo cáo tồn theo tỉnh/thành. V23 có ràng buộc `UNIQUE(inventory.product_id)` và `CHECK (soluong >= 0 AND selled >= 0)`.
