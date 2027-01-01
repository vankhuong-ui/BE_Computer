# Luồng 04 — Chatbot tư vấn sản phẩm

Chatbot kết hợp tra cứu catalog/trạng thái còn hàng với Groq tùy cấu hình. `POST /api/chat` là endpoint public, dùng được cho cả khách chưa đăng nhập và khách đã đăng nhập; hội thoại quản lý theo `sessionId`, không gắn với tài khoản. Tình trạng hàng được đọc từ kho thống nhất nhưng chỉ trả trạng thái `Còn hàng` / `Tạm hết hàng` cho khách (không tiết lộ số lượng tồn kho chính xác); chatbot hỗ trợ ngữ cảnh sản phẩm đang xem thông qua `productId`.

## 1. Thành phần và cấu hình

- API: `ChatController` (`POST /api/chat`).
- Nghiệp vụ: `ChatbotServiceImpl`, `ChatbotCatalogMatcher`, `ChatbotPerformanceAdvisor` (phân tích hồ sơ phần cứng đa nhu cầu: game/FPS, đồ họa, lập trình, văn phòng theo thông số thật), `ChatbotContextAndReplyBuilder` (dựng ngữ cảnh DB & câu trả lời cục bộ), `ChatbotGuardrail`.
- Rate limit, lịch sử phiên & sản phẩm đang xem: `RedisRateLimiterService` (Redis Upstash kết hợp circuit-breaker 60 giây fallback sang bộ nhớ RAM giới hạn 4.096 bucket / 1.024 phiên chat để tránh gián đoạn trên Free Tier).
- Giao diện: `FE_Computer/assets/js/chat-widget.js`.
- Chuỗi 3 model Groq mặc định: `groq.model=qwen/qwen3.8-27b` và `groq.fallback-models=openai/gpt-oss-20b,qwen/qwen3-32b`; API key nằm trong `GROQ_API_KEY`. Không ghi khóa thật vào tài liệu hoặc mã nguồn.

## 2. Luồng xử lý

```mermaid
flowchart TD
    A["POST /api/chat: message, sessionId, productId?"] --> B["Giới hạn IP 60/phút và session 15/phút<br/>(Redis + RAM Circuit Fallback)"]
    B -->|"Vượt giới hạn"| C["Trả lời yêu cầu chờ"]
    B -->|"Thiếu rate limiter bean / IP khi cần Groq"| D["Từ chối tạm thời, không gọi model"]
    B -->|"Được phép"| E["Kiểm tra đầu vào bằng ChatbotGuardrail"]
    E -->|"Không hợp lệ"| F["Trả lời từ chối/nhắc quy tắc"]
    E -->|"Hợp lệ"| G["Nhận diện ý định, nhu cầu phần cứng, productId/Redis & khoảng giá"]
    G --> H["Tìm sản phẩm & phân tích specs (ChatbotPerformanceAdvisor) trong kho một showroom"]
    H --> I["ChatbotContextAndReplyBuilder dựng dữ liệu cửa hàng & câu trả lời cục bộ"]
    I --> P{"Thuộc local fast path?"}
    P -->|"Có: ý định đơn giản hoặc tồn kho/bảo hành sản phẩm đang xem"| Q["Sanitize & trả lời cục bộ"]
    P -->|"Không"| J{"Có Groq API key?"}
    J -->|"Không"| K["Trả lời cục bộ dự phòng"]
    J -->|"Có"| L["Gọi chuỗi model Groq<br/>(qwen3.8-27b → gpt-oss-20b → qwen3-32b)"]
    L -->|"Thất bại"| K
    L -->|"Có phản hồi"| M["Lọc đầu ra (chặn đối thủ & lộ số lượng tồn), dùng fallback nếu không đạt"]
    M --> N["Trả câu trả lời và lưu lịch sử 6 lượt (TTL 20 phút)"]
    K --> N
    Q --> N
```

Rate limit dùng bucket IP cố định 60 request/phút và bucket session 15 request/phút; `sessionId` client không còn là khóa duy nhất. Session ID được làm sạch, giới hạn độ dài và băm SHA-256 trước khi dùng làm khóa lịch sử (tối đa 6 lượt = 12 tin nhắn, TTL 20 phút). Khi Redis tạm gián đoạn, `RedisRateLimiterService` mở circuit-breaker trong 60 giây và tự động chuyển sang bộ đếm & bộ nhớ phiên giới hạn trong RAM để chatbot không bị treo hoặc mất ngữ cảnh; nếu bean `RedisRateLimiterService` không được cấu hình hoặc thiếu `clientIp` khi cần gọi Groq, chatbot vẫn từ chối gọi model (fail-closed).

IP lấy từ `HttpServletRequest.getRemoteAddr()`. `server.forward-headers-strategy=native` để Tomcat chỉ áp dụng header chuyển tiếp khi kết nối đến từ proxy khớp cấu hình `internal-proxies`, thay vì tin header do mọi client gửi. Nếu proxy triển khai không thuộc dải tin cậy mặc định, cần cấu hình `server.tomcat.remoteip.internal-proxies` đúng theo địa chỉ proxy thực tế; không mở rộng danh sách theo giá trị do client cung cấp. Vẫn cần smoke test trên staging để xác nhận request giả mạo `X-Forwarded-For` không đổi được IP bucket và request qua proxy tin cậy nhận đúng IP client. Không dùng raw header trực tiếp trong controller.

Khi có session key, lịch sử gần đây được gửi thành các message `user`/`assistant` riêng, không ghép vào khối dữ kiện cửa hàng của system prompt. Nếu client gửi `productId` (từ nút **Tư vấn ngay** trên card sản phẩm hoặc trang chi tiết `detailproductuser.html`), backend ghim sản phẩm đó vào ngữ cảnh ưu tiên và lưu nhớ theo phiên trong Redis (`chat:prod:<sessionKey>`, TTL 15 phút) để hiểu các câu hỏi nối tiếp như *"máy này còn hàng không?"*, *"bảo hành bao lâu?"*. System prompt yêu cầu model chỉ dùng giá, trạng thái `Còn hàng`/`Tạm hết hàng` và chính sách từ dữ liệu backend, tuyệt đối không nêu số lượng tồn kho; `ChatbotGuardrail` chặn mọi phản hồi rò rỉ số lượng máy còn trong kho.

Câu hỏi về địa chỉ, giờ hoạt động hoặc hotline được nhận diện như thông tin showroom, không cần truy vấn catalog. Các dữ kiện này lấy từ `StoreConstants` và được đưa vào câu trả lời cục bộ lẫn ngữ cảnh Groq; khi đủ điều kiện local fast path, chatbot trả lời cục bộ mà không gọi Groq.

Local fast path có chọn lọc: không gọi Groq cho lời chào/cảm ơn/giới thiệu khả năng và một số ý định cửa hàng, bảo hành, sửa chữa, thanh toán hoặc đặt mua khi không có sản phẩm được ghép; cũng trả lời cục bộ cho câu hỏi tồn kho/bảo hành của sản phẩm đang xem. Câu hỏi hiệu năng, lọc khoảng giá, danh sách sản phẩm, sản phẩm rẻ/đắt nhất và các trường hợp sản phẩm khác vẫn đi qua Groq khi có API key. Nếu thiếu key hoặc chuỗi model lỗi, câu trả lời cục bộ được dùng làm fallback.

## 3. Fallback và giới hạn

- Thiếu API key hoặc tất cả model trong chuỗi dự phòng lỗi: trả lời cục bộ được tạo từ dữ liệu catalog/ý định đã nhận diện.
- Câu hỏi thông tin showroom có câu trả lời cục bộ chính xác, gồm địa chỉ, hotline, giờ hoạt động và đường dẫn tới khu showroom.
- Output guardrail lọc phản hồi AI trước khi trả về frontend; frontend escape nội dung và chỉ chuyển đổi liên kết nội bộ được whitelist.
- Khi không có Groq, fallback cục bộ vẫn trả lời FAQ showroom, giá và trạng thái `Còn hàng`/`Tạm hết hàng`, bảo hành, sửa chữa, thanh toán, sản phẩm đang xem và liên kết thao tác; các nhóm này được bao phủ trong `ChatbotHybridTest`.
- Khi Redis tạm lỗi, `RedisRateLimiterService` chuyển sang bộ đếm cố định trong RAM (circuit-breaker 60s) để vẫn giữ rate limit và lịch sử phiên; nếu thiếu `RedisRateLimiterService` bean hoặc thiếu IP khi có Groq key thì luồng chatbot vẫn fail-closed.
- Trạng thái `Còn hàng`/`Tạm hết hàng` chỉ đáng tin tại thời điểm truy vấn; kiểm tra số lượng tồn kho thực tế vẫn được thực hiện khi tạo đơn ở backend.
