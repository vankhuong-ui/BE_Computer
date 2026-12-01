# Luồng 05 — Bảo hành, sửa chữa và đánh giá

## 1. Bảo hành điện tử

Thẻ bảo hành được dựng từ các đơn đã thanh toán; mốc bắt đầu lấy từ `orders.paid_at`. Thời hạn chính lấy từ `products.warranty_months`; nếu dữ liệu cũ không có thời hạn hợp lệ, service có quy tắc fallback theo danh mục. Serial theo từng đơn vị có dạng `BH-{orderId}-{productId}-{unitNumber}`.

Khách gửi yêu cầu qua `POST /api/warranty/claims`. Backend xác thực quyền sở hữu đơn, sản phẩm/số lượng đã mua, thời hạn và yêu cầu đang xử lý trùng. Admin cập nhật trạng thái theo chuyển tiếp hợp lệ; các trạng thái chính gồm `PENDING`, `RECEIVED`, `REPAIRING`, `COMPLETED` và `REJECTED`.

## 2. Đặt lịch sửa chữa

`POST /api/repairs` hỗ trợ khách đăng nhập và khách vãng lai. `serviceMethod=AT_STORE` nghĩa là tiếp nhận tại showroom duy nhất; `AT_HOME` yêu cầu địa chỉ hỗ trợ tận nơi. `repair_bookings` không lưu tên hay ID chi nhánh. Khách theo dõi yêu cầu trong `profile.html`, Admin xử lý tại `admin-repairs.html`.

## 3. Đánh giá sản phẩm

`POST /api/reviews` yêu cầu người dùng sở hữu đơn đã `PAID` hoặc `COMPLETED`, sản phẩm phải có trong đơn và chưa được đánh giá cho cặp đơn/sản phẩm đó. Đánh giá được trả qua `GET /api/reviews/product/{productId}`.

`ReviewModerationGuard` chặn nội dung rỗng/không có ý nghĩa, ngôn từ xúc phạm và spam/liên kết ngoài; phê bình và so sánh lịch sự, kể cả nêu tên đơn vị bán lẻ khác, được phép. AI moderation được tắt mặc định (`REVIEW_MODERATION_AI_ENABLED=false`) và fail-open khi lỗi. Hiện chưa có trạng thái chờ duyệt: đánh giá hợp lệ được công khai ngay sau khi lưu.
