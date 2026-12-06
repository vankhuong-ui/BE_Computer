# Luồng 06 — Đánh Giá Sản Phẩm & Kiểm Duyệt Bình Luận 2 Lớp

Tài liệu này mô tả chi tiết luồng gửi đánh giá sản phẩm đã mua, cơ chế kiểm duyệt bình luận 2 lớp (Client + Server/AI), tổng hợp điểm sao thực tế vào Catalog và quyền quản trị xóa bình luận vi phạm.

---

## 1. Các thành phần tham gia trong Code

- **Backend (`REVIEW` module):**
  - `REVIEW/controller/ReviewController.java` — các endpoint `/api/reviews`, `/api/reviews/product/{product_id}`, `/api/reviews/check`, `/api/reviews/{id}` (khách tự xóa đánh giá của mình), `/api/reviews/admin` (lọc quản trị theo sao/sản phẩm/từ khóa), `/api/reviews/admin/{id}`.
  - `REVIEW/service/impl/ReviewServiceImpl.java` — xác thực quyền sở hữu đơn hàng, trạng thái thanh toán, chống đánh giá trùng theo cặp `(orderId, productId)`.
  - `REVIEW/service/ReviewModerationGuard.java` — bộ lọc kiểm duyệt bình luận 2 lớp (Deterministic NLP tiếng Việt/tiếng Anh + tùy chọn AI Groq fail-open).
  - `REVIEW/service/impl/ReviewStatsServiceImpl.java` — tính điểm trung bình (`avgRating`) và tổng lượt đánh giá (`reviewCount`) thực tế cho sản phẩm.
  - `REVIEW/entity/Review.java`, `ReviewRepository.java`, `CreateReviewRequest.java`, `ReviewResponse.java`.
- **Frontend (`FE_Computer`):**
  - `review.html` — biểu mẫu chấm sao (`1–5`) và nhập nhận xét kèm bộ đếm ký tự (`0 / 1000`).
  - `assets/js/review-moderation.js` — kiểm tra tức thời phía trình duyệt (`checkReviewCommentClient`) đồng bộ quy tắc với `ReviewModerationGuard`.
  - `order.html` — kiểm tra trạng thái đã đánh giá (`GET /api/reviews/check`) trên các đơn hoàn tất để hiện nút *Đánh giá* hoặc huy hiệu *Đã đánh giá*.
  - `detailproductuser.html` — hiển thị phân trang danh sách đánh giá công khai kèm tên người gửi (`reviewerName`), điểm sao trung bình thực tế, nút khách tự xóa bình luận của mình và nút xóa vi phạm cho Admin.
  - `admin-product.html` — phân khu kiểm soát bình luận tập trung cho Admin (lọc sản phẩm có bình luận, lọc theo mức sao `1★–5★`, `≤ 3★` và từ khóa).

---

## 2. Sơ đồ tuần tự gửi & kiểm duyệt đánh giá

```mermaid
sequenceDiagram
    actor U as Khách hàng (Đã mua)
    participant FE as Frontend (order.html / review.html)
    participant CM as review-moderation.js
    participant BE as ReviewController / ReviewServiceImpl
    participant MG as ReviewModerationGuard
    participant DB as PostgreSQL (orders, reviews)

    U->>FE: Mở Đơn hàng đã thanh toán (order.html)
    FE->>BE: GET /api/reviews/check?orderId=...&productId=... (Bearer JWT)
    BE->>DB: Kiểm tra đơn thuộc tài khoản JWT & existsByOrderIdAndProductId
    BE-->>FE: false (Chưa đánh giá) -> Hiện nút "Đánh giá"

    U->>FE: Chọn số sao (1-5) & nhập bình luận tại review.html
    FE->>CM: checkReviewCommentClient(comment)
    alt Vi phạm ngay tại Client (link rác, từ tục, vô nghĩa)
        CM-->>FE: Chặn gửi & hiển thị lý do lịch sự tại chỗ
    else Hợp lệ ở Client
        FE->>BE: POST /api/reviews { orderId, productId, rating, comment }
        BE->>MG: validateAndSanitize(comment)
        MG->>MG: Lớp 1: Chặn link ngoài, ký tự vô nghĩa, giải mã lách luật & lọc từ cấm
        opt review.moderation.ai-enabled=true
            MG->>MG: Lớp 2: Gọi Groq AI phân loại ALLOW / BLOCK (fail-open nếu lỗi mạng)
        end
        BE->>DB: Xác thực chủ sở hữu đơn + trạng thái PAID/COMPLETED + sản phẩm thuộc đơn
        BE->>DB: Kiểm tra chưa tồn tại đánh giá cho (orderId, productId) -> Lưu Review
        BE-->>FE: 200 OK ("Đánh giá sản phẩm thành công!")
    end
```

---

## 3. Các quy tắc bảo mật & ràng buộc nghiệp vụ

1. **Chỉ khách đã mua và thanh toán mới được đánh giá:**
   - `ReviewServiceImpl.createReview` lấy tài khoản từ `SecurityUtils.requireCurrentAccount()` (không nhận `accountId` từ body).
   - Gọi `ordersService.requireOwnedOrderWithDetails(orderId, account.getId())` để chống truy cập chéo đơn hàng người khác (IDOR).
   - Đơn hàng bắt buộc ở trạng thái `PAID` hoặc `COMPLETED`, và `productId` phải nằm trong `order.getOrderItems()`.
2. **Mỗi sản phẩm trong một đơn chỉ đánh giá tối đa 1 lần:**
   - Kiểm tra `reviewRepository.existsByOrderIdAndProductId(orderId, productId)` trước khi lưu.
3. **Hiển thị trung thực trên Storefront:**
   - Khi sản phẩm chưa có đánh giá (`reviewCount == 0`), giao diện không hiển thị điểm sao giả lập. Điểm sao trên thẻ và trang chi tiết hoàn toàn lấy từ dữ liệu thực qua `ReviewStatsServiceImpl`.
4. **Quyền tự xóa của tác giả & hậu kiểm của Quản trị viên:**
   - Người dùng đã đăng nhập có thể tự xóa đánh giá của chính mình qua `DELETE /api/reviews/{id}` (backend đối chiếu `accountId` chủ sở hữu đơn hàng của đánh giá).
   - Admin có thể tra cứu tập trung qua `GET /api/reviews/admin` và xóa vĩnh viễn đánh giá vi phạm qua `DELETE /api/reviews/admin/{id}` (`@PreAuthorize("hasAnyAuthority('ADMIN', 'ROLE_ADMIN')")`).

---

## 4. Cơ chế kiểm duyệt ngôn từ 2 lớp (`ReviewModerationGuard`)

Bộ kiểm duyệt được thiết kế đặc biệt cho tiếng Việt trong lĩnh vực phần cứng máy tính nhằm **chặn triệt để ngôn từ xúc phạm/lách luật nhưng không bao giờ chặn nhầm góp ý kỹ thuật chính đáng**:

- **Giới hạn & Chống rác:**
  - Độ dài tối đa `1000` ký tự; tối thiểu có chữ/số có nghĩa (loại bỏ chuỗi chỉ gồm ký tự đặc biệt hoặc lặp vô nghĩa như `"aaaaaaaa"`).
  - Chặn đường dẫn ngoài và link rút gọn (`http://`, `https://`, `www.`, `zalo.me/`, `t.me/`, `bit.ly/`, `tinyurl.com/`, `shopee.vn/`, `lazada.vn/`, `tiki.vn/`).
- **Khử lách luật (De-obfuscation) trước khi đối chiếu:**
  - Xóa dấu câu chèn giữa các chữ cái (`n.g.u` -> `ngu`, `l*ồ*n` -> `lồn`).
  - Gom chuỗi gõ rời từng ký tự (`n g u` -> `ngu`, `d k m` -> `dkm`).
  - Rút gọn ký tự lặp kéo dài (`nguuuu` -> `ngu`).
  - Giải mã chữ số thay chữ cái (leetspeak: `0->o`, `1/!->i`, `3->e`, `4/@->a`, `$->s` khi đứng cạnh chữ cái, ví dụ `v@i l0n` -> `vai lon`, nhưng vẫn giữ nguyên tên mã phần cứng như `i5 13400` hay `100%`).
- **Tách từ điển có dấu và không dấu để tránh dương tính giả (False Positive):**
  - Các từ dễ trùng âm tiếng Việt được kiểm tra trên bản chuẩn hóa **NFC có dấu** để các thuật ngữ máy tính hợp lệ như *"màn hình lớn"*, *"chế độ ngủ"*, *"ngôn ngữ"*, *"tai nghe đeo êm"*, *"giao hàng buổi sáng"*, *"các cổng kết nối"* luôn được phép đi qua.
  - Cho phép các đánh giá 1–2 sao phê bình chất lượng sản phẩm/dịch vụ hoặc so sánh giá một cách văn minh, lịch sự.
- **Lớp 2 — AI Moderation tùy chọn (`review.moderation.ai-enabled`):**
  - Mặc định tắt (`false`) để phản hồi tức thì `0ms`; khi bật sẽ gửi ngữ cảnh sang Groq LLM để phát hiện công kích cá nhân tinh vi và tự động `fail-open` nếu dịch vụ AI tạm gián đoạn.
