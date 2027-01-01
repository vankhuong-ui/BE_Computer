# Luồng 03 — Thanh Toán Trực Tuyến (SePay VietQR + WebSocket & VNPay)

Tài liệu này mô tả chi tiết hai luồng thanh toán điện tử tích hợp trong hệ thống: **Chuyển khoản ngân hàng tự động qua SePay (VietQR + Webhook + WebSocket Real-time)** và **Cổng thanh toán VNPay (HMAC-SHA512)**.

---

## 1. Các thành phần tham gia trong Code

- **Cấu hình:** `ORDER/config/SePayConfig.java`, `ORDER/config/VNPayConfig.java`, `PRODUCT/config/WebSocketConfig.java`
- **Controller:** `ORDER/controller/PaymentController.java`
- **Service & DTO:** `ORDER/service/impl/PaymentServiceImpl.java`, `SePayPaymentInfoResponse.java`, `SePayWebhookRequest.java`, `VerifyPaymentRequest.java`
- **Frontend:** `checkout.html`, `order.html` (hiển thị modal QR + kết nối SockJS/STOMP + cơ chế polling dự phòng), `payment-result.html`, `admin-payment.html`

---

## 2. Luồng Thanh toán VietQR Tự động qua SePay

```mermaid
sequenceDiagram
    actor U as Khách hàng (App Ngân hàng)
    participant FE as Frontend (order.html / checkout.html)
    participant BE as PaymentController / PaymentServiceImpl
    participant WS as WebSocket (/topic/payment/{orderId})
    participant SP as SePay Server
    participant DB as PostgreSQL (orders, payments)

    FE->>BE: GET /api/payment/create-sepay/{orderId} (Bearer JWT)
    BE->>DB: Kiểm tra đơn thuộc tài khoản & chưa COMPLETED/CANCELLED
    BE-->>FE: Trả qrUrl (qr.sepay.vn), STK, số tiền & nội dung chuyển khoản "DH{orderId}"

    FE->>WS: Mở kết nối SockJS(/ws) & Subscribe "/topic/payment/{orderId}"
    Note over FE: Đồng thời bật polling dự phòng mỗi vài giây<br/>GET /api/payment/order/{orderId}/latest

    U->>SP: Quét mã VietQR trên điện thoại & chuyển khoản (nội dung DH{orderId})
    SP->>BE: POST /api/payment/sepay-webhook (Header Authorization: Apikey <key>)

    BE->>BE: 1. Đối chiếu SEPAY_WEBHOOK_API_KEY
    BE->>BE: 2. Lọc transferType == "in" (bỏ qua giao dịch tiền ra, trả 200 OK)
    BE->>DB: 3. Kiểm tra chống trùng lặp transactionId = "SEPAY_{id}" (Idempotency)
    BE->>BE: 4. Tách mã đơn bằng Regex: DH\s*(\d+) (giao dịch cá nhân trả 200 OK)
    BE->>DB: 5. Kiểm tra đơn tồn tại, chưa CANCELLED & transferAmount >= totalAmount
    alt Đủ tiền & Đơn hợp lệ
        BE->>DB: Cập nhật orders.status = "COMPLETED" & Lưu Payment (SUCCESS, code "00")
    else Chuyển thiếu tiền hoặc Đơn đã hủy
        BE->>DB: Lưu bản ghi Payment (FAILED, code "AMOUNT_MISMATCH" / "ORDER_CANCELLED")
    end
    BE->>WS: convertAndSend("/topic/payment/{orderId}", { event: "PAYMENT_UPDATED", orderId, status })
    WS-->>FE: Nhận tín hiệu SUCCESS -> Gọi API JWT kiểm tra lại trạng thái đơn -> Đóng Modal QR & báo thành công!
    BE-->>SP: 200 OK
```

### Các chốt an toàn quan trọng trong `processSePayWebhook`:
1. **Xác thực nguồn gọi (Fail-Closed + Constant-Time):** Bắt buộc cấu hình `SEPAY_WEBHOOK_API_KEY` trên máy chủ và đối chiếu header `Authorization: Apikey <key>` bằng `MessageDigest.isEqual(...)` để chống timing attack và chặn tuyệt đối webhook giả mạo.
2. **Bảo mật kênh WebSocket (Signal-Only):** Topic công khai `/topic/payment/{orderId}` chỉ phát tín hiệu tối giản (`event`, `orderId`, `status`), không phát chi tiết giao dịch ngân hàng nhạy cảm; trình duyệt nhận tín hiệu sẽ xác thực lại qua API bảo vệ bằng JWT (`GET /api/payment/order/{orderId}/latest` / `/api/orders/{orderId}`).
3. **Idempotency & khóa dòng bi quan:** Các luồng cập nhật trạng thái đơn hàng (`processSePayWebhook`, `/verify`, `updateStatus` kể cả `OrderExpirationScheduler`, và `cancelledOrder`) khóa dòng `orders` bằng `SELECT ... FOR UPDATE` (`findByIdForUpdate` / `findByIdAndAccountIdForUpdate`, không kèm `LEFT JOIN FETCH`). Cùng cặp `(payment_gateway, transaction_id)` đã ghi nhận sẽ trả bản ghi cũ; unique index trong `V25__add_payments_gateway_txn_unique_index.sql` là lớp bảo vệ cuối, bỏ qua `NULL` và `'0'`.
4. **Không gây vòng lặp Retry cho giao dịch ngoài luồng:** Giao dịch tiền ra (`out`) hoặc chuyển khoản cá nhân không chứa tiền tố `DH{mã_đơn}` được ghi nhận log nhẹ và trả `HTTP 200 OK` thay vì ném lỗi `400`, giúp SePay không gửi lại nhiều lần.
5. **Bảo vệ đơn đã hủy (`CANCELLED`):** Nếu khách chuyển khoản muộn vào một đơn đã bị hủy (đã hoàn kho), hệ thống không tự động bật lại `COMPLETED` mà ghi nhận bản ghi `Payment` với mã `ORDER_CANCELLED` để Admin đối soát hoàn tiền.
6. **Gửi Email xác nhận đặt hàng & kích hoạt bảo hành bất đồng bộ (`OrderNotificationService` + `BrevoEmailClient`):** Ngay khi tạo đơn mới (`OrdersServiceImpl`), hệ thống gọi `@Async sendOrderCreatedEmailAsync(...)`; khi đơn chuyển `COMPLETED` (qua SePay Webhook, VNPay hoặc Admin xác nhận), gọi `@Async sendOrderPaidEmailAsync(...)` gửi kèm đầy đủ dải mã Serial bảo hành (`BH-{orderId}-{productId}-1` đến `BH-{orderId}-{productId}-{qty}`) và đường dẫn `/bao-hanh`, `/don-hang`.
7. **Thanh toán trùng trên đơn đã hoàn tất:** Với VNPay, cùng transaction đã lưu được trả lại đúng bản ghi cũ. Nếu transaction thành công có mã khác đến cho đơn `COMPLETED`, hệ thống lưu thêm payment `SUCCESS` với `responseCode = "DUPLICATE_PAYMENT"` để đối soát; không thay đổi trạng thái/`paidAt` và không gửi lại email hoặc thông báo.

---

## 3. Luồng Thanh toán qua Cổng VNPay Sandbox (`HMAC-SHA512`)

```mermaid
sequenceDiagram
    actor U as Khách hàng
    participant FE as Frontend
    participant BE as PaymentController / PaymentServiceImpl
    participant VNP as Cổng VNPay Sandbox
    participant DB as PostgreSQL

    FE->>BE: GET /api/payment/create-vnpay/{orderId}
    BE->>BE: Chuẩn hóa IPv4 (X-FORWARDED-FOR), tạo tham số vnp_Amount (x100),<br/>vnp_TxnRef = orderId, hết hạn sau 15 phút & ký HMAC-SHA512
    BE-->>FE: Trả paymentUrl
    FE->>VNP: Chuyển hướng trình duyệt sang trang thanh toán VNPay
    U->>VNP: Nhập thẻ test & xác nhận OTP trên VNPay
    VNP-->>FE: Redirect về vnpay.return-url (payment-result.html?vnp_Amount=...&vnp_SecureHash=...)
    FE->>BE: POST /api/payment/verify { params }
    BE->>BE: Kiểm tra HMAC-SHA512, parse mã đơn/số tiền
    BE->>DB: Khóa dòng đơn, đối chiếu tổng tiền
    BE->>DB: Kiểm tra giao dịch VNPAY đã ghi nhận theo transaction_id
    alt Cùng transaction đã có
        DB-->>BE: Trả bản ghi payment cũ
    else Chưa ghi nhận transaction này
        alt Đơn đã COMPLETED
            alt Transaction thành công khác
                BE->>DB: Lưu payment SUCCESS / DUPLICATE_PAYMENT
                Note over BE,DB: Giữ nguyên đơn và paidAt; không gửi email/thông báo lần nữa
            else Transaction không thành công
                DB-->>BE: Trả payment gần nhất của đơn (nếu có)
            end
        else Đơn đã CANCELLED
            BE->>DB: Lưu payment FAILED / ORDER_CANCELLED
        else Đơn chưa hoàn tất
            alt Transaction thành công
                BE->>DB: Lưu payment SUCCESS, cập nhật đơn COMPLETED và paidAt
                BE->>BE: Gửi email/thông báo khi đơn chuyển trạng thái
            else Transaction thất bại
                BE->>DB: Lưu payment FAILED với mã lỗi tương ứng
            end
        end
    end
    BE-->>FE: Trả PaymentResponse để hiển thị kết quả giao dịch
```

Luồng VNPay trong phạm vi hiện tại sử dụng **redirect về frontend rồi gọi `POST /api/payment/verify`** để backend xác minh chữ ký và cập nhật dữ liệu. **Chưa triển khai VNPay IPN server-to-server**; không cấu hình URL IPN trong môi trường VNPay của đợt này.

Backend chỉ đánh dấu đơn đã thanh toán khi cả `vnp_ResponseCode` và `vnp_TransactionStatus` đều bằng `"00"`. Backend xác minh chữ ký, khóa dòng đơn, đối chiếu số tiền và kiểm tra transaction đã ghi nhận. Cùng transaction VNPay trả về bản ghi cũ, không tạo payment mới. Transaction thành công khác trên đơn đã `COMPLETED` được lưu với `status = "SUCCESS"` và `responseCode = "DUPLICATE_PAYMENT"` để đối soát hoàn tiền; trạng thái đơn và `paidAt` không đổi, không gửi lại email/thông báo. WebSocket chỉ phát tín hiệu trạng thái; frontend vẫn dựa vào kết quả API để hiển thị.

### Ràng buộc DB chống trùng (`V25__add_payments_gateway_txn_unique_index.sql`):
- Migration kiểm tra dữ liệu trùng trước bằng khối `DO $$ ... RAISE EXCEPTION ... $$` (**không tự động xóa dữ liệu cũ**).
- Tạo partial unique index `uq_payments_gateway_transaction_id` trên `(payment_gateway, transaction_id) WHERE transaction_id IS NOT NULL AND transaction_id <> '0'`.
