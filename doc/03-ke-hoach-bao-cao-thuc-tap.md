# Kế hoạch hoàn thiện báo cáo thực tập — HK COMPUTER

> Tài liệu làm việc để viết và rà soát báo cáo. Đây là kế hoạch dựa trên tài liệu kỹ thuật và mã nguồn hiện có trong repository; không thay thế mẫu trình bày hoặc quy định chính thức của khoa/trường.

## 1. Mục tiêu và nguyên tắc

- Giữ nguyên các chương hiện có của báo cáo nếu mẫu của trường đã quy định; chỉ điều chỉnh nội dung cần thiết để trọng tâm phân tích, thiết kế là **chatbot tư vấn sản phẩm** và **thanh toán trực tuyến**.
- Giới hạn tối đa **50 trang tính từ Chương 1** theo yêu cầu đã nêu. Phần đầu báo cáo thường nằm trước Chương 1; cách tính tài liệu tham khảo và phụ lục phải kiểm tra theo hướng dẫn của trường.
- Mọi mô tả, sơ đồ, bảng dữ liệu, ảnh chụp và số liệu phải đối chiếu với hệ thống hoặc kết quả chạy thực tế. Không tự thêm chức năng, cột dữ liệu, kết quả kiểm thử hay số liệu chưa có bằng chứng.
- Phân biệt rõ **thiết kế/luồng hiện thực**, **kết quả kiểm thử** và **đề xuất tương lai**.
- Không đưa API key, mật khẩu, token, thông tin webhook thật hoặc dữ liệu cá nhân vào báo cáo và ảnh chụp.

## 2. Rút kinh nghiệm từ hai báo cáo tham khảo

### Nên áp dụng

1. Nêu bài toán thực tế, người dùng, mục tiêu và phạm vi trước khi trình bày công nghệ.
2. Dùng sơ đồ để giải thích kiến trúc và luồng; mỗi sơ đồ phải được giới thiệu, phân tích và dẫn chiếu trong phần văn bản.
3. Mô tả dữ liệu và kiểm thử cụ thể; nêu cách đo, tập dữ liệu, điều kiện chạy và giới hạn của kết quả.
4. Có ảnh giao diện hoặc bằng chứng chạy hệ thống nhưng chỉ chọn ảnh phục vụ cho lập luận.
5. Nêu hạn chế và hướng phát triển thay vì kết luận quá mức từ một lần thử nghiệm.

### Cần tránh

- Không sao chép nguyên nội dung, bố cục hoặc số liệu của báo cáo mẫu.
- Không kéo dài báo cáo bằng lý thuyết AI, ảnh giao diện lặp lại hoặc mô tả các nghiệp vụ ngoài trọng tâm.
- Không khẳng định chatbot Hybrid luôn tốt hơn mọi phương pháp: kết quả hiện có cho thấy kết quả phụ thuộc thước đo và quy tắc chấm; cần nêu cả lỗi định dạng/link nếu sử dụng số liệu này.
- Không dùng số trang của báo cáo mẫu làm căn cứ thay cho quy định của trường.

## 3. Bố cục và ngân sách trang đề xuất

Giữ tên và số chương theo mẫu trường/báo cáo hiện tại. Nếu được chủ động sắp xếp, có thể dùng cấu trúc dưới đây. Các khoảng trang là **ngân sách nội dung**, không phải chuẩn bắt buộc:

| Phần nội dung từ Chương 1 | Nội dung chính | Ngân sách |
|---|---|---:|
| Chương 1 — Giới thiệu đề tài và đơn vị thực tập | Giới thiệu ngắn đơn vị thực tập; bối cảnh, vấn đề, mục tiêu, phạm vi, phương pháp và bố cục báo cáo | 5 trang |
| Chương 2 — Cơ sở lý thuyết và công nghệ | Chỉ trình bày kiến thức trực tiếp phục vụ chatbot, thanh toán, backend và dữ liệu | 5 trang |
| Chương 3 — Khảo sát và phân tích yêu cầu | Hiện trạng, tác nhân, yêu cầu chức năng/phi chức năng, phạm vi và kiến trúc tổng quan | 5 trang |
| Chương 4 — Phân tích và thiết kế chatbot, thanh toán | Luồng hoạt động, sơ đồ, ERD, bảng dữ liệu và xử lý ngoại lệ | 17 trang |
| Chương 5 — Cài đặt, kiểm thử và đánh giá | Phần hiện thực liên quan, ca kiểm thử, kết quả, giới hạn | 8 trang |
| Kết luận và hướng phát triển | Kết quả đạt được, hạn chế, hướng tiếp theo | 2 trang |
| Dự phòng | Bảng, hình, căn chỉnh và yêu cầu phát sinh | 3 trang |
| **Tổng mục tiêu** |  | **45 trang** |

Nếu trường tính **tài liệu tham khảo/phụ lục** vào giới hạn 50 trang, phải trừ số trang tương ứng khỏi ngân sách trên. Phần đầu như lời cảm ơn, mục lục, danh mục hình/bảng thường nằm trước Chương 1 nhưng chỉ được xem là ngoài giới hạn khi quy định của trường xác nhận.

## 4. Phần đầu báo cáo và quy cách trình bày

Đặt trước Chương 1, theo đúng thứ tự trong mẫu của trường:

1. Bìa và trang phụ bìa.
2. Nhận xét/đánh giá và lời cảm ơn nếu mẫu yêu cầu.
3. Mục lục.
4. Danh mục từ viết tắt — chỉ liệt kê thuật ngữ xuất hiện nhiều lần.
5. Danh mục hình và danh mục bảng — tạo tự động từ caption trong Word.
6. Tóm tắt nếu trường yêu cầu.

Quy cách cần chốt theo mẫu trường: font, cỡ chữ, lề, giãn dòng, cách đánh số trang, tiêu đề chương, caption hình/bảng, trích dẫn và quy tắc phụ lục. Không tự coi một quy cách phổ biến là quy định chính thức nếu chưa đối chiếu hướng dẫn.

## 5. Nội dung chi tiết theo chương

### Chương 1 — Giới thiệu

- Có phần **giới thiệu đơn vị thực tập** theo đúng vị trí mà mẫu trường yêu cầu (Chương 1 hoặc chương riêng về đơn vị thực tập): tên chính xác, lĩnh vực hoạt động, sản phẩm/dịch vụ, cơ cấu hoặc bộ phận thực tập và vị trí/nhiệm vụ của sinh viên. Chỉ dùng thông tin đã xác minh; thường dành khoảng 1–2 trang.
- Phân biệt **đơn vị tiếp nhận thực tập** với **đơn vị/chủ thể của hệ thống HK COMPUTER**. Chỉ giới thiệu HK COMPUTER như công ty thực tập nếu thông tin thực tế xác nhận hai bên là một; nếu không, nêu rõ mối liên hệ giữa đề tài và đơn vị thực tập, không gán nhầm thông tin công ty.
- Giới thiệu ngắn về nhu cầu tư vấn sản phẩm và xử lý thanh toán trong cửa hàng máy tính.
- Nêu vấn đề: khách cần tra cứu sản phẩm/chính sách nhanh; cửa hàng cần ghi nhận và đối soát thanh toán chính xác.
- Mục tiêu báo cáo gắn với hệ thống HK COMPUTER hiện có.
- Phạm vi tập trung vào chatbot và thanh toán; các chức năng catalog, tài khoản, đơn hàng chỉ trình bày khi cần để giải thích hai luồng.
- Nêu phương pháp: khảo sát hệ thống, đọc mã nguồn/schema, xây dựng sơ đồ, chạy kiểm thử và tổng hợp kết quả.

### Chương 2 — Cơ sở lý thuyết và công nghệ

Chỉ giữ phần cần để hiểu thiết kế:

- REST API, xác thực JWT và phân quyền ở mức cần thiết.
- Chatbot kết hợp dữ liệu catalog với mô hình ngôn ngữ; guardrail, fallback và giới hạn gọi.
- PostgreSQL, Redis và vai trò của từng nơi lưu trữ.
- Thanh toán VietQR/SePay, webhook, tính lặp an toàn (idempotency), VNPay và chữ ký HMAC-SHA512.
- WebSocket chỉ phát tín hiệu trạng thái; dữ liệu chi tiết được lấy lại qua API xác thực.

Không dành nhiều trang cho lịch sử AI, giải thích thuật toán không được dùng trong hệ thống hoặc tổng quan công nghệ không liên quan.

### Chương 3 — Khảo sát, yêu cầu và kiến trúc

- Mô tả ngắn hệ thống HK COMPUTER và vấn đề cần giải quyết; đây là phần giới thiệu hệ thống/đề tài, không thay thế phần giới thiệu đơn vị thực tập ở Chương 1 hoặc chương riêng theo mẫu trường.
- Tác nhân: khách chưa đăng nhập, khách hàng đã đăng nhập, backend, cơ sở dữ liệu, Groq, SePay/VNPay.
- Yêu cầu chức năng của chatbot: nhận câu hỏi, tìm sản phẩm/chính sách, hỗ trợ ngữ cảnh sản phẩm, từ chối nội dung ngoài phạm vi.
- Yêu cầu chức năng thanh toán: tạo thông tin thanh toán, nhận/xác minh kết quả, ghi nhận trạng thái và thông báo kết quả.
- Yêu cầu phi chức năng liên quan: an toàn dữ liệu, chống giả mạo webhook, chống xử lý trùng, khả năng fallback, tính sẵn sàng và khả năng kiểm thử.
- Đưa một sơ đồ kiến trúc tổng quan; phần chi tiết dành cho Chương 4.

Không cần bảng Use Case tổng quát dài nếu không bị mẫu trường yêu cầu. Có thể trình bày yêu cầu theo bảng ngắn hoặc đoạn văn có mã yêu cầu.

### Chương 4 — Phân tích và thiết kế chatbot, thanh toán

#### 4.1. Phạm vi và tác nhân chatbot

- Endpoint `POST /api/chat` là public; **khách chưa đăng nhập và khách hàng đã đăng nhập đều có thể sử dụng**.
- Với hiện trạng mã nguồn, hai nhóm gọi cùng luồng chatbot; không mô tả chatbot cá nhân hóa theo tài khoản, đơn hàng hay lịch sử mua vì hội thoại được quản lý theo `sessionId`, không phải dữ liệu hội thoại gắn với tài khoản.
- Chatbot tư vấn catalog/chính sách; chỉ trả `Còn hàng` hoặc `Tạm hết hàng`, không tiết lộ số lượng tồn kho.
- Nếu mở rộng sang dữ liệu cá nhân hóa, phải ghi là hướng phát triển trừ khi đã hiện thực và kiểm thử.

#### 4.2. Luồng chatbot cần trình bày

Mô tả tuần tự:

1. Người dùng gửi `message`, `sessionId` tùy chọn và `productId` tùy chọn.
2. Backend áp dụng giới hạn theo IP/session; giới hạn hiện mô tả trong tài liệu kỹ thuật là 60 yêu cầu/phút/IP và 15 yêu cầu/phút/session.
3. Guardrail kiểm tra đầu vào; nội dung không hợp lệ/ngoài phạm vi được từ chối phù hợp.
4. Hệ thống nhận diện nhu cầu, tìm dữ liệu sản phẩm thật và tạo câu trả lời cục bộ; `productId` hỗ trợ câu hỏi nối tiếp về sản phẩm đang xem.
5. Nếu thuộc local fast path (ý định đơn giản không ghép sản phẩm hoặc tồn kho/bảo hành của sản phẩm đang xem), trả lời cục bộ. Các truy vấn hiệu năng, khoảng giá, danh sách và cực trị giá không thuộc fast path; nếu có key thì gọi chuỗi Groq và lọc đầu ra.
6. Nếu thiếu API key hoặc các model lỗi, sử dụng câu trả lời dự phòng cục bộ theo khả năng hiện thực.
7. Trả kết quả; lịch sử hội thoại được giới hạn trong Redis (tối đa 6 lượt, TTL 20 phút theo tài liệu hiện có).

Thể hiện ít nhất các nhánh: khách chưa đăng nhập/đã đăng nhập (cùng quyền truy cập chatbot), vượt rate limit, câu hỏi sai/ngoài phạm vi, có/không có API key, model lỗi, Redis gián đoạn, câu hỏi có `productId`.

#### 4.3. Luồng thanh toán cần trình bày

**SePay/VietQR**

1. Khách đã đăng nhập yêu cầu tạo thông tin thanh toán cho đơn hàng.
2. Backend kiểm tra quyền sở hữu/trạng thái đơn và trả mã QR, số tiền, nội dung chuyển khoản.
3. Khách chuyển khoản; SePay gọi webhook.
4. Backend xác thực API key; lọc giao dịch tiền vào; kiểm tra mã giao dịch để chống trùng; đọc mã đơn; xác minh đơn, trạng thái và số tiền.
5. Giao dịch hợp lệ cập nhật đơn/thanh toán; giao dịch thiếu tiền hoặc đơn đã hủy được ghi nhận theo nhánh xử lý tương ứng, không tự hoàn tất đơn đã hủy.
6. WebSocket phát tín hiệu tối giản; frontend gọi API có JWT để kiểm tra lại. Polling là phương án dự phòng nếu giao diện đang dùng.

**VNPay**

1. Khách đã đăng nhập yêu cầu URL thanh toán.
2. Backend tạo tham số giao dịch, thời hạn và chữ ký HMAC-SHA512.
3. Khách thanh toán trên VNPay; frontend nhận redirect và gửi dữ liệu để backend xác minh.
4. Backend kiểm tra chữ ký, số tiền và mã phản hồi; cập nhật đơn, lưu bản ghi thanh toán và trả kết quả. Phạm vi hiện tại chỉ có redirect + `/api/payment/verify`, không có VNPay IPN.
5. Nếu cùng transaction VNPay đã lưu, trả bản ghi cũ. Nếu transaction thành công khác đến cho đơn `COMPLETED`, lưu payment `SUCCESS`/`DUPLICATE_PAYMENT` để đối soát, giữ nguyên đơn và `paidAt`, không gửi lại email/thông báo.

Vẽ riêng luồng SePay và VNPay nếu gộp làm sơ đồ khó đọc. Phân biệt rõ redirect trình duyệt với xác minh phía backend; không xem redirect thành bằng chứng thanh toán đáng tin nếu chưa xác minh chữ ký.

#### 4.4. ERD và bảng dữ liệu

- Vẽ ERD gọn, chỉ giữ bảng trực tiếp tham gia các luồng: `account`, `user_addresses` (nếu dùng giao hàng), `branches` (nếu cần giải thích quan hệ lịch sử), `products`, `inventory`, `orders`, `order_items`, `payments`; có thể thêm `brands`/`categories` nếu cần giải thích truy vấn catalog.
- Mô tả khóa chính, khóa ngoại và các cột quan trọng dựa trên migration/entity thật.
- Tập trung giải thích quan hệ `orders`–`order_items`–`payments`, sản phẩm với tồn kho, và tài khoản với đơn hàng.
- Lịch sử chatbot hiện lưu trong Redis; **không vẽ bảng hội thoại trong PostgreSQL nếu schema không có bảng đó**.
- Không cần đưa toàn bộ 18 bảng nghiệp vụ vào ERD của Chương 4; có thể ghi rõ đây là ERD phạm vi chatbot/thanh toán và dẫn tới tài liệu schema đầy đủ.

#### 4.5. Danh sách sơ đồ nên có

Giữ khoảng 4–6 hình có mục đích rõ ràng:

1. Kiến trúc tổng quan liên quan hai luồng.
2. Activity diagram chatbot, thể hiện cả khách chưa đăng nhập và khách đã đăng nhập cùng sử dụng.
3. Sequence diagram chatbot giữa người dùng, frontend, backend, Redis, PostgreSQL và Groq.
4. Sequence diagram thanh toán SePay (webhook/idempotency).
5. Sequence diagram VNPay (tạo URL/chữ ký/xác minh).
6. ERD phạm vi dữ liệu liên quan.

Có thể ghép sơ đồ nếu vẫn dễ đọc; không chèn sơ đồ tổng quát trùng lặp. Nếu dùng PlantUML, lưu source `.puml`, render SVG/PNG, kiểm tra chữ và mũi tên sau khi xuất; dùng cùng quy ước tên tác nhân, trạng thái và font trong toàn báo cáo. Mỗi hình phải có số, caption, nguồn (nếu cần) và được nhắc đến trong nội dung.

### Chương 5 — Cài đặt, kiểm thử và đánh giá

#### Kiểm thử chatbot

- Dùng bộ dữ liệu có mã câu hỏi, nhóm tình huống, đầu vào, kết quả kỳ vọng, kết quả thực tế và trạng thái đạt/không đạt.
- Repository hiện có 20 câu Dev và 60 câu Held-out Test trong `HK_COMPUTER_Chatbot_Eval_v1`; trình bày đúng cấu hình, snapshot catalog, model, thời điểm chạy và quy tắc chấm.
- So sánh Local Rule-based, Pure LLM và Hybrid chỉ khi tái chạy hoặc xác nhận kết quả đầu ra tương ứng.
- Báo cáo riêng độ đúng nghiêm ngặt, độ đúng dữ kiện, retrieval, an toàn, link hành động, fallback và độ trễ; giải thích mẫu số/cách tính.
- Lần chạy mới nhất ngày 01/01/2027: Hybrid strict accuracy **61.7% (37/60)**, Local **91.7% (55/60)**, Pure LLM **15.0% (9/60)**. Phân tích bổ sung chỉ chuẩn hóa 7 ca định dạng giá cho Hybrid **44/60 (73.3%)**; ghi rõ đây không phải điểm tự động. Không kết luận Hybrid tốt nhất về mọi chỉ số.
- Mô tả đúng hiện trạng local fast path chọn lọc; không gọi định tuyến hiện tại là local-first toàn diện. Nêu riêng 16 câu Hybrid không gọi Groq (6 fast path, 10 guardrail) và không so sánh latency nếu cách đo giữa hai phương pháp khác nhau.
- Nêu lỗi còn lại như khác định dạng số, thiếu link, câu hỏi đồng nghĩa/chính tả; không che các trường hợp này.

#### Kiểm thử thanh toán

Lập bảng ca kiểm thử và điền kết quả sau khi chạy. Tối thiểu gồm:

| Mã | Tình huống | Kết quả mong đợi |
|---|---|---|
| PAY-01 | Tạo QR SePay cho đơn hợp lệ của khách | Trả thông tin QR/nội dung thanh toán hợp lệ |
| PAY-02 | Webhook đúng API key, tiền vào đủ và mã đơn hợp lệ | Ghi nhận thanh toán và cập nhật trạng thái theo thiết kế |
| PAY-03 | Webhook sai/thiếu API key | Từ chối xử lý |
| PAY-04 | Gửi lại cùng mã giao dịch SePay/VNPay | Trả bản ghi cũ, không tạo bản ghi payment trùng |
| PAY-05 | Giao dịch tiền ra hoặc không có mã đơn | Không hoàn tất đơn |
| PAY-06 | Số tiền thiếu hoặc đơn đã hủy | Không đánh dấu đã thanh toán; ghi nhận nhánh lỗi phù hợp |
| PAY-07 | VNPay chữ ký sai hoặc số tiền không khớp | Xác minh thất bại, không hoàn tất đơn |
| PAY-08 | Thanh toán VNPay hợp lệ | Ghi nhận giao dịch và trả kết quả thành công |
| PAY-09 | Khách truy cập đơn không thuộc tài khoản | Không cho đọc/tạo thanh toán trái quyền |
| PAY-10 | VNPay thành công với transaction khác trên đơn đã `COMPLETED` | Lưu payment `SUCCESS`/`DUPLICATE_PAYMENT`; không đổi trạng thái/`paidAt`, không gửi lại email/thông báo |

Ghi rõ môi trường là sandbox/test hay production; không dùng giao dịch thật nếu không được phép. Không điền “Đạt” trước khi kiểm thử thực tế.

## 6. Nguồn sự thật trong repository

Đối chiếu báo cáo với các tài liệu dưới đây và mã nguồn tương ứng:

- [Tổng quan tài liệu kỹ thuật](./README.md)
- [Kiến trúc hệ thống](./01-kien-truc-he-thong.md)
- [Cơ sở dữ liệu và Flyway V1–V25](./02-co-so-du-lieu.md)
- [Luồng thanh toán SePay/VNPay](./flows/03-luong-thanh-toan-sepay-vnpay.md)
- [Luồng chatbot AI Hybrid](./flows/04-luong-ai-chatbot-hybrid.md)
- [Kết quả thực nghiệm chatbot](./ai-eval/ket-qua-thuc-nghiem.md)
- [Bộ câu hỏi đánh giá chatbot](./ai-eval/danh-sach-cau-hoi-test.md)
- [CSV benchmark mới nhất](./ai-eval/benchmark_results_test60_20270101_143454.csv)
- [JSON benchmark mới nhất](./ai-eval/benchmark_summary_20270101_143454.json)

Quy tắc đối chiếu: tài liệu Markdown hỗ trợ định hướng; khi có khác biệt, kiểm tra implementation, migration và kết quả kiểm thử mới nhất. Không ghi API key hoặc dữ liệu nhạy cảm trong báo cáo.

## 7. Kế hoạch triển khai theo thứ tự

1. **Chốt thể thức:** lấy mẫu/hướng dẫn khoa, xác định chính xác giới hạn trang, cách tính tài liệu tham khảo/phụ lục và chuẩn trích dẫn.
2. **Khóa phạm vi:** xác nhận tên đề tài, mục tiêu và tên chương; giữ các chương không thuộc trọng tâm, chỉ lược nội dung lặp/ngoài phạm vi.
3. **Đối chiếu chức năng:** kiểm tra chatbot public, ranh giới dữ liệu tài khoản, các endpoint thanh toán, trạng thái đơn và bảng schema hiện hành.
4. **Vẽ sơ đồ:** hoàn thiện activity chatbot, sequence chatbot, sequence SePay, sequence VNPay và ERD từ nguồn thật; render và rà lỗi.
5. **Viết Chương 4 trước:** mô tả hai luồng từ đầu vào đến đầu ra, ngoại lệ, bảng liên quan; sau đó viết Chương 1–3 và Chương 5 cho nhất quán.
6. **Chạy kiểm thử:** lưu ngày chạy, commit/version, môi trường, cấu hình không chứa bí mật và kết quả; chỉ đưa các số liệu có thể tái kiểm tra.
7. **Rà tính nhất quán:** thuật ngữ, trạng thái thanh toán, tên bảng/cột, mã ca kiểm thử, số hình/bảng, tham chiếu chéo và kết luận.
8. **Rà trang và trình bày:** tạo mục lục/danh mục tự động; kiểm tra số trang từ Chương 1 theo đúng quy định trường; để dự phòng thay vì chạm sát 50 trang.
9. **Rà soát cuối:** kiểm tra lỗi chính tả, nguồn trích dẫn, ảnh chụp, che dữ liệu nhạy cảm, PDF xuất ra và khả năng đọc của sơ đồ.

## 8. Checklist trước khi nộp

- [ ] Đã xác nhận quy định tính 50 trang với khoa/trường.
- [ ] Phần đầu có mục lục và các danh mục trường yêu cầu; số trang danh mục cập nhật tự động.
- [ ] Chương 4 tập trung chatbot và thanh toán; không sa vào các nghiệp vụ phụ.
- [ ] Luồng chatbot nói đúng rằng cả khách chưa đăng nhập và đã đăng nhập đều dùng endpoint public; không khẳng định có cá nhân hóa theo tài khoản.
- [ ] Luồng thanh toán mô tả đúng xác thực, webhook/chữ ký, chống trùng và cập nhật trạng thái.
- [ ] VNPay mô tả redirect + `/verify`, không ghi IPN; có nhánh cùng transaction và transaction thành công khác trên đơn đã `COMPLETED`.
- [ ] ERD chỉ thể hiện bảng có thật; không nhầm lịch sử Redis thành bảng PostgreSQL.
- [ ] Tất cả số liệu kiểm thử có dữ liệu, cách chấm, môi trường và ngày chạy.
- [ ] Kết quả AI nêu rõ giới hạn và không khẳng định Hybrid thắng trên mọi thước đo.
- [ ] Mỗi hình/bảng có caption, đánh số nhất quán và được dẫn trong nội dung.
- [ ] Không còn API key, mật khẩu, token hoặc thông tin cá nhân trong tài liệu/ảnh.
- [ ] Tổng số trang nằm trong giới hạn chính thức và còn trang dự phòng.
