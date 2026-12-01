# Luồng 02 — Giỏ hàng, tồn kho và đặt hàng một showroom

Tài liệu này mô tả giỏ hàng PostgreSQL/Redis và luồng đặt hàng theo mô hình vận hành hiện tại: **giao diện một showroom chính (`HN-THAIHA` — 123 Thái Hà), Backend tự động gắn chi nhánh chính trên nền schema bảo toàn bảng `branches`**.

## 1. Thành phần

- Giỏ hàng: `CartController`, `CartServiceImpl`, `RedisCartServiceImpl`.
- Chi nhánh & Tồn kho: `BranchController`, `BranchServiceImpl` (`app.branch.multi-enabled=false` mặc định), `InventoryController`, `InventoryServiceImpl`.
- Đơn hàng: `OrderController`, `OrdersServiceImpl`, `OrderExpirationScheduler`.
- Giao diện: `cart.html`, `checkout.html`, `order.html`, `admin-inventory.html`, `admin-orders.html`.

## 2. Giỏ hàng

- Tất cả API giỏ hàng (`/api/cart/add`, `/{productId}/update`, `/{id}`, `/my-cart`) đều bắt buộc xác thực qua Bearer Access Token và lấy `accountId` từ `SecurityUtils.requireCurrentAccount()`.
- PostgreSQL lưu bền vững từng sản phẩm và số lượng theo tài khoản; Redis hỗ trợ đọc nhanh và tự động đồng bộ lại từ PostgreSQL khi cache trống.
- Migration `V23` duy nhất hóa sản phẩm trong giỏ theo `(account_id, product_id)` và ràng buộc `quality > 0`.

## 3. Tạo đơn & Bảo vệ đổi địa chỉ

```mermaid
flowchart TD
    A["Khách xem giỏ và chọn giao nhận"] --> B{"Hình thức nhận?"}
    B -->|"HOME_DELIVERY"| C["Xác thực địa chỉ thuộc chủ sở hữu trong Access Token"]
    B -->|"STORE_PICKUP"| D["Nhận tại showroom chính HK COMPUTER, 123 Thái Hà"]
    C & D --> E["Kiểm tra & trừ tồn kho tại chi nhánh chính HN-THAIHA"]
    E -->|"Thiếu hàng"| F["Từ chối tạo đơn, giữ nguyên giỏ"]
    E -->|"Đủ hàng"| G["Lưu Orders (pickupBranch nếu nhận tại quầy) & OrderItems trong transaction"]
    G --> H["Xóa các sản phẩm đã đặt khỏi giỏ & phát thông báo WebNotification"]
    H --> I["Thanh toán qua SePay/VietQR hoặc VNPay"]
```

- Frontend không cần truyền `branchId`; `OrdersServiceImpl` tự động lấy chi nhánh chính từ `BranchService.getPrimaryBranch()` để gán `Orders.pickupBranch` (khi `STORE_PICKUP`) và `OrderItem.branch`.
- API đổi địa chỉ đơn hàng (`PUT /api/orders/{id}/update-address`) kiểm tra đồng thời: đơn hàng thuộc `accountId` trong Access Token, địa chỉ mới thuộc `accountId` đó, và đơn hàng **đang ở trạng thái `UNPAID`** (từ chối đổi địa chỉ đối với đơn đã `COMPLETED` hoặc `CANCELLED`).

## 4. Hủy đơn và hoàn kho

Đơn `UNPAID` có thể do khách tự hủy (`PUT /api/orders/{id}/cancel`), Admin hủy hoặc `OrderExpirationScheduler` thu hồi khi quá hạn. Hệ thống kiểm tra trạng thái hợp lệ để không hoàn kho lặp và cộng trả lại số lượng vào kho của chi nhánh chính `HN-THAIHA`.

## 5. Quản lý kho & Khóa bảo vệ chi nhánh

- Admin nhập hàng, điều chỉnh kiểm kê và lọc tồn kho tại một kho chính đang hoạt động (`br.active = true`).
- DB giữ nguyên ràng buộc `uk_inventory_product_branch (product_id, branch_id)` và `ck_inventory_non_negative CHECK (soluong >= 0 AND selled >= 0)`.
- `BranchServiceImpl` chặn xóa vật lý mọi chi nhánh và chặn vô hiệu hóa hoặc đổi mã chi nhánh chính `HN-THAIHA`; khi cần mở rộng đa chi nhánh về sau chỉ việc bật `MULTI_BRANCH_ENABLED=true`.
