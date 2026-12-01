# Luồng 05 — Bảo hành, sửa chữa và đánh giá

## 1. Bảo hành điện tử

Thẻ bảo hành được dựng từ các đơn đã thanh toán; mốc bắt đầu lấy từ `orders.paid_at`. Thời hạn chính lấy từ `products.warranty_months`; nếu dữ liệu cũ không có thời hạn hợp lệ, service có quy tắc fallback theo danh mục. Serial theo từng đơn vị có dạng `BH-{orderId}-{productId}-{unitNumber}`.

Khách gửi yêu cầu qua `POST /api/warranty/claims`. Backend xác thực quyền sở hữu đơn, sản phẩm/số lượng đã mua, thời hạn và yêu cầu đang xử lý trùng. Admin cập nhật trạng thái theo chuyển tiếp hợp lệ; các trạng thái chính gồm `PENDING`, `RECEIVED`, `REPAIRING`, `COMPLETED` và `REJECTED`.

## 2. Đặt lịch sửa chữa

`POST /api/repairs` hỗ trợ cả khách đã đăng nhập (lấy `Account` qua `SecurityUtils.findCurrentAccount()`) lẫn khách vãng lai. `serviceMethod=AT_STORE` nghĩa là tiếp nhận tại showroom chính (`123 Thái Hà`); `AT_HOME` yêu cầu nhập địa chỉ hỗ trợ tận nơi. Ở tầng DB, cột `repair_bookings.branch_name` được giữ nguyên và tự động gán tên showroom chính từ `BranchService` để bảo toàn tính tương thích ngược. Khách theo dõi lịch hẹn trong `profile.html`, Admin lọc và cập nhật tiến độ tại `admin-repairs.html`.

## 3. Đánh giá sản phẩm

`POST /api/reviews` và `GET /api/reviews/check` đều bắt buộc xác thực người dùng sở hữu đơn hàng (`ordersService.requireOwnedOrderWithDetails(orderId, account.getId())`). Đối với tạo đánh giá mới, đơn phải ở trạng thái `PAID` hoặc `COMPLETED`, sản phẩm có trong đơn và chưa từng được đánh giá cho cặp `(orderId, productId)` đó. Danh sách đánh giá công khai cùng điểm sao trung bình thực tế được trả qua `GET /api/reviews/product/{productId}` và tổng hợp vào catalog qua `ReviewStatsServiceImpl`. Quản trị viên có thể xóa đánh giá vi phạm qua `DELETE /api/reviews/admin/{id}`.

`ReviewModerationGuard` chặn nội dung rỗng/không có ý nghĩa, ngôn từ xúc phạm và spam/liên kết ngoài; phê bình và so sánh lịch sự, kể cả nêu tên đơn vị bán lẻ khác, được phép. AI moderation được tắt mặc định (`REVIEW_MODERATION_AI_ENABLED=false`) và fail-open khi lỗi. Hiện chưa có trạng thái chờ duyệt: đánh giá hợp lệ được công khai ngay sau khi lưu.
