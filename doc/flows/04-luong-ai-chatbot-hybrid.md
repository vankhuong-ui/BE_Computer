# Luồng 04 — Chatbot tư vấn sản phẩm

Chatbot kết hợp tra cứu catalog/trạng thái còn hàng với Groq tùy cấu hình. Tình trạng hàng được đọc từ kho thống nhất nhưng chỉ trả trạng thái `Còn hàng` / `Tạm hết hàng` cho khách (không tiết lộ số lượng tồn kho chính xác); chatbot hỗ trợ ngữ cảnh sản phẩm đang xem thông qua `productId`.

## 1. Thành phần và cấu hình

- API: `ChatController` (`POST /api/chat`).
- Nghiệp vụ: `ChatbotServiceImpl`, `ChatbotCatalogMatcher`, `ChatbotPerformanceAdvisor`, `ChatbotGuardrail`.
- Rate limit và lịch sử phiên: `RedisRateLimiterService`.
- Giao diện: `FE_Computer/assets/js/chat-widget.js`.
- Model mặc định và model dự phòng được cấu hình bởi `groq.model` và `groq.fallback-models`; API key nằm trong `GROQ_API_KEY`. Không ghi khóa thật vào tài liệu hoặc mã nguồn.

## 2. Luồng xử lý

```mermaid
flowchart TD
    A["POST /api/chat: message, sessionId, productId?"] --> B["Giới hạn IP 60/phút và session 15/phút"]
    B -->|"Vượt giới hạn"| C["Trả lời yêu cầu chờ"]
    B -->|"Redis lỗi/không cấu hình khi cần Groq"| D["Từ chối tạm thời, không gọi model"]
    B -->|"Được phép"| E["Kiểm tra đầu vào bằng ChatbotGuardrail"]
    E -->|"Không hợp lệ"| F["Trả lời từ chối/nhắc quy tắc"]
    E -->|"Hợp lệ"| G["Nhận diện ý định, sản phẩm đang xem (productId/Redis) và khoảng giá"]
    G --> H["Tìm sản phẩm và trạng thái Còn hàng/Tạm hết hàng trong catalog một kho"]
    H --> I["Tạo dữ liệu cửa hàng và câu trả lời cục bộ dự phòng"]
    I --> J{"Có Groq API key?"}
    J -->|"Không"| K["Trả lời cục bộ"]
    J -->|"Có"| L["Gọi chuỗi model Groq"]
    L -->|"Thất bại"| K
    L -->|"Có phản hồi"| M["Lọc đầu ra, dùng fallback nếu không đạt"]
    M --> N["Trả câu trả lời và lưu lịch sử phiên"]
    K --> N
```

Rate limit dùng bucket IP cố định 60 request/phút và bucket session 15 request/phút; `sessionId` client không còn là khóa duy nhất. Session ID được làm sạch, giới hạn độ dài và băm trước khi dùng làm khóa lịch sử Redis. Khi Redis báo lỗi hoặc bucket không thể kiểm tra, API không gọi Groq và trả thông báo tạm thời; nếu Redis bean không được cấu hình trong khi có Groq key, chatbot cũng từ chối gọi model.

IP lấy từ `HttpServletRequest.getRemoteAddr()`. `server.forward-headers-strategy=native` để Tomcat chỉ áp dụng header chuyển tiếp khi kết nối đến từ proxy khớp cấu hình `internal-proxies`, thay vì tin header do mọi client gửi. Nếu proxy triển khai không thuộc dải tin cậy mặc định, cần cấu hình `server.tomcat.remoteip.internal-proxies` đúng theo địa chỉ proxy thực tế; không mở rộng danh sách theo giá trị do client cung cấp. Vẫn cần smoke test trên staging để xác nhận request giả mạo `X-Forwarded-For` không đổi được IP bucket và request qua proxy tin cậy nhận đúng IP client. Không dùng raw header trực tiếp trong controller.

Khi có session key, lịch sử gần đây được gửi thành các message `user`/`assistant` riêng, không ghép vào khối dữ kiện cửa hàng của system prompt. Nếu client gửi `productId` (từ nút **Tư vấn ngay** trên card sản phẩm hoặc trang chi tiết `detailproductuser.html`), backend ghim sản phẩm đó vào ngữ cảnh ưu tiên và lưu nhớ theo phiên trong Redis (`chat:prod:<sessionKey>`, TTL 15 phút) để hiểu các câu hỏi nối tiếp như *"máy này còn hàng không?"*, *"bảo hành bao lâu?"*. System prompt yêu cầu model chỉ dùng giá, trạng thái `Còn hàng`/`Tạm hết hàng` và chính sách từ dữ liệu backend, tuyệt đối không nêu số lượng tồn kho; `ChatbotGuardrail` chặn mọi phản hồi rò rỉ số lượng máy còn trong kho.

Câu hỏi về địa chỉ, giờ hoạt động hoặc hotline được nhận diện như thông tin showroom, không cần truy vấn catalog. Các dữ kiện này lấy từ `StoreConstants` và được đưa vào cả câu trả lời cục bộ lẫn ngữ cảnh Groq; tính năng vẫn hoạt động khi thiếu API key.

## 3. Fallback và giới hạn

- Thiếu API key hoặc tất cả model trong chuỗi dự phòng lỗi: trả lời cục bộ được tạo từ dữ liệu catalog/ý định đã nhận diện.
- Câu hỏi thông tin showroom có câu trả lời cục bộ chính xác, gồm địa chỉ, hotline, giờ hoạt động và đường dẫn tới khu showroom.
- Output guardrail lọc phản hồi AI trước khi trả về frontend; frontend escape nội dung và chỉ chuyển đổi liên kết nội bộ được whitelist.
- Khi không có Groq, fallback cục bộ vẫn trả lời FAQ showroom, giá và trạng thái `Còn hàng`/`Tạm hết hàng`, bảo hành, sửa chữa, thanh toán, sản phẩm đang xem và liên kết thao tác; các nhóm này được bao phủ trong `ChatbotHybridTest`.
- Redis lỗi không được fail-open cho luồng chatbot; các limiter khác vẫn giữ hành vi fail-open hiện có.
- Trạng thái `Còn hàng`/`Tạm hết hàng` chỉ đáng tin tại thời điểm truy vấn; kiểm tra số lượng tồn kho thực tế vẫn được thực hiện khi tạo đơn ở backend.
