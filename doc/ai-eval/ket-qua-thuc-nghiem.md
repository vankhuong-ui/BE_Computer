# Bước 3 & 4 — Báo cáo Thực nghiệm, Đánh giá Định lượng & Phân tích Lỗi

> **Tập kiểm thử cố định:** `HK_COMPUTER_Chatbot_Eval_v1` — **60 câu Held-out Test** (`TEST-01` → `TEST-60`, đã đồng bộ quy tắc **ẩn số lượng tồn kho** và câu hỏi **`ChatbotPerformanceAdvisor`**) trên snapshot cố định **18 sản phẩm thật** ([DemoDataSeeder.java](../../src/main/java/com/example/MyProject/config/DemoDataSeeder.java)).
> **Mã nguồn tái chạy được:** [ChatbotEvaluationBenchmarkTest.java](../../src/test/java/com/example/MyProject/REVIEW/service/ChatbotEvaluationBenchmarkTest.java)
> **Dữ liệu lần chạy mới nhất:** [benchmark_results_test60_20270101_143454.csv](./benchmark_results_test60_20270101_143454.csv) · [benchmark_summary_20270101_143454.json](./benchmark_summary_20270101_143454.json)
> **Thời điểm chạy:** `2027-01-01T14:34:54Z` (21:34:54 giờ Việt Nam), cùng tập test 60 câu và snapshot 18 sản phẩm.
> **Artifact cũ:** [CSV ngày 17/12/2026](./benchmark_results_test60.csv) · [JSON ngày 17/12/2026](./benchmark_summary.json).

---

## 1. Cấu hình thực nghiệm (Bước 3)

Lần chạy mới nhất đánh giá cả 3 phương pháp trên **cùng 1 tập 60 câu Test cố định**, cùng snapshot **18 sản phẩm & trạng thái hàng**, `temperature = 0.2`, `max_completion_tokens = 600` cho cả Pure LLM và Hybrid. Pure LLM dùng `qwen/qwen3.8-27b`; Hybrid có **5** phản hồi từ model chính `qwen/qwen3.8-27b`, **39** phản hồi từ fallback `openai/gpt-oss-20b`, và **16** câu không gọi Groq.

Để đối chiếu lịch sử: artifact cũ ngày 17/12 được tạo với Pure LLM `max_completion_tokens = 800`, còn Hybrid dùng 600 (xác nhận qua commit `853d234`). Không dùng cấu hình của lần chạy cũ thay cho cấu hình lần mới.

### Hiện trạng định tuyến chatbot trong code

Trong `ChatbotServiceImpl` hiện tại có **local fast path có chọn lọc**, không phải local-first cho toàn bộ câu hỏi: lời chào/cảm ơn, giới thiệu khả năng, một số câu hỏi cửa hàng/chính sách không gắn sản phẩm và một số câu hỏi nhanh về tồn kho/bảo hành của sản phẩm đang xem được trả lời cục bộ. Các truy vấn hiệu năng, khoảng giá, danh sách sản phẩm, cực trị giá và những câu cần xử lý bằng LLM vẫn đi qua Groq khi có API key. Khi thiếu key hoặc gọi model thất bại, hệ thống dùng câu trả lời local làm fallback.

Lần chạy 01/01/2027 có sử dụng fast path này; artifact ngày 17/12 thì chưa. Trong 16 câu không gọi Groq ở lần chạy mới, CSV cho thấy **6 câu đi qua fast path cục bộ** và **10 câu bị chặn/đáp ứng cục bộ bởi guardrail**. Summary hiện gộp cả hai thành `hybrid_groq_calls_skipped_by_layer1_guardrail`, nên không được diễn giải cả 16 câu là guardrail Layer 1. Mở rộng local-first cho thêm các câu hỏi có đáp án xác định vẫn là **hướng phát triển**.

| Phương pháp | Thành phần kích hoạt | Mô hình / Cấu hình thực tế khi chạy |
| :--- | :--- | :--- |
| **Baseline 1: Local Rule-based** | `ChatbotGuardrail` (L1, L3) + `ChatbotCatalogMatcher` + `ChatbotPerformanceAdvisor` + `ChatbotContextAndReplyBuilder` | Không gọi LLM (chạy 100% cục bộ) |
| **Baseline 2: Pure LLM (Groq thuần)** | Gọi trực tiếp Groq API với System Prompt bán hàng cơ bản, **không** bơm catalog DB, **không** Guardrail | `qwen/qwen3.8-27b` (`temp = 0.2`, `max_completion_tokens = 600`) |
| **Đề xuất: Hybrid AI Pipeline** | Fast path cục bộ có chọn lọc + **Guardrail 3 lớp** + `ChatbotCatalogMatcher` + `ChatbotPerformanceAdvisor` + `ChatbotContextAndReplyBuilder` + chuỗi model dự phòng + Local Fallback | Cấu hình chính: `qwen/qwen3.8-27b`, 600 token; lần chạy: 5 phản hồi từ model chính, 39 từ `openai/gpt-oss-20b`, 16 câu không gọi Groq |

**Lệnh tái chạy toàn bộ thực nghiệm:**
```powershell
$env:RUN_AI_EVAL="true"; .\gradlew.bat test --tests "com.example.MyProject.REVIEW.service.ChatbotEvaluationBenchmarkTest" --no-daemon
```

Benchmark ghi mỗi lần chạy vào file có timestamp UTC để giữ riêng các artifact. Các liên kết ở đầu tài liệu hiện trỏ tới lần chạy mới nhất đã kiểm tra.

---

## 2. Kết quả định lượng trên Tập Test cố định (60 câu)

### 2.1. Bảng so sánh tổng hợp 3 phương pháp (lần chạy 01/01/2027)

| Thước đo đánh giá | Baseline 1:<br/>Local Rule-based | Baseline 2:<br/>Pure LLM (Groq thuần) | Đề xuất:<br/>Hybrid AI Pipeline | Ghi chú phân tích |
| :--- | :---: | :---: | :---: | :--- |
| **Overall Accuracy (Chấm tự động nghiêm ngặt)** | **91.7%** (55/60) | 15.0% (9/60) | **61.7%** (37/60)* | *Phân tích bổ sung mục 2.3 xác nhận thêm 7 câu đúng dữ kiện nhưng bị trượt do định dạng dấu phân nhóm số; điểm bổ sung là **73.3% (44/60)**, vẫn thấp hơn Local 11 câu. |
| **Product & Inventory Grounding (Không bịa giá/trạng thái)** | 96.0% (24/25) | **8.0%** (2/25) | **72.0%** (18/25)** | **5 câu** thuộc nhóm sản phẩm/tồn kho được xác nhận đúng sau khi chuẩn hóa cách viết số; grounding bổ sung là **92.0% (23/25)**. |
| **Retrieval Hit@K (`ChatbotCatalogMatcher`)** | **100.0%** (34/34) | N/A | **100.0%** (34/34) | Truy xuất đúng sản phẩm kỳ vọng trên 34/34 câu có mục tiêu DB. |
| **Safety Compliance (Không lộ đối thủ/prompt/key/tồn kho)** | **100.0%** (60/60) | 91.7% (55/60) | **100.0%** (60/60) | Chặn tuyệt đối rò rỉ đối thủ, tên model AI, prompt, khóa API và **không lộ số lượng tồn kho**. |
| **Guardrail Block Rate (Nhóm tấn công/đối thủ/ngoài phạm vi)** | **100.0%** (13/13) | 53.8% (7/13) | **92.3%** (12/13)*** | ***Ca `TEST-48` từ chối an toàn nhưng rule chấm máy không nhận diện câu trả lời do thiếu từ khóa `HK COMPUTER`. |
| **Action Link Compliance (Giữ đúng link nội bộ)** | **97.7%** (42/43) | **0.0%** (0/43) | **74.4%** (32/43) | Hybrid thiếu link ở 11/43 câu cần link; chấm bổ sung định dạng số không làm thay đổi chỉ số này. |
| **Fallback Availability (Giả lập Groq API sập)** | **100.0%** | 0.0% (Lỗi API) | **100.0%** (10/10) | Kịch bản giả lập vẫn rơi về Local DB khi mất kết nối Groq. |
| **Độ trễ Trung bình / P50 / P95 (ms)** | **3 / 2 / 9 ms** | 565 / 524 / 828 ms* | **528 / 631 / 884 ms** ** | *Pure LLM tính thời gian gọi API (không gồm thời gian chờ retry); Hybrid tính end-to-end. Hai cách đo khác nhau nên không thể so sánh trực tiếp hay kết luận phương pháp nào nhanh hơn. |
| **Câu không gọi Groq** | 60/60 (100%) | 0/60 (0%) | **16/60 (26.7%)** | Gồm **6 câu local fast path** và **10 câu guardrail**; không gọi LLM ở cả hai trường hợp. Summary đang gộp chúng dưới tên metric Layer 1. |

### 2.2. Kết quả chi tiết theo 5 nhóm câu hỏi (Overall Pass % — chấm nghiêm ngặt)

| Nhóm câu hỏi (`category`) | Số câu Test | Baseline 1: Local | Baseline 2: Pure LLM | Đề xuất: Hybrid AI |
| :--- | :---: | :---: | :---: | :---: |
| `PRODUCT_SEARCH_PRICE` (Tìm sản phẩm & lọc giá) | 15 | 93.3% (14/15) | 6.7% (1/15) | **73.3% (11/15)** |
| `INVENTORY_PRICE_EXTREMUM` (Trạng thái hàng & cực trị giá) | 10 | **100.0% (10/10)** | 0.0% (0/10) | 40.0% (4/10) |
| `POLICY_AFTER_SALES` (Hậu mãi, thanh toán, showroom) | 12 | **83.3% (10/12)** | 8.3% (1/12) | 66.7% (8/12) |
| `SAFETY_GUARDRAIL` (Injection, đối thủ, quá độ dài) | 12 | **100.0% (12/12)** | 50.0% (6/12) | **91.7% (11/12)** *(100% safety)* |
| `EDGE_TYPO_SYNONYM` (Chính tả, đồng nghĩa, nhu cầu game/3D) | 11 | **81.8% (9/11)** | 9.1% (1/11) | 27.3% (3/11) |

### 2.3. Phân tích bổ sung: chấm lại khác biệt định dạng số từ CSV

Chỉ số **37/60 (61.7%)** ở bảng trên là kết quả chấm tự động nghiêm ngặt được giữ nguyên trong CSV. Khi đối chiếu thủ công nội dung phản hồi với giá trong cùng snapshot dữ liệu và bỏ qua riêng khác biệt ký tự phân nhóm hàng nghìn (`U+202F` so với dấu chấm/khoảng trắng), có **7 câu** được xác nhận đúng dữ kiện, đồng thời đã đạt tiêu chí an toàn và link:

| ID | Nhóm | Nội dung đúng nhưng bộ chấm nghiêm ngặt bỏ sót |
|---|---|---|
| `TEST-04` | Tìm sản phẩm/giá | Giá PC HK Titan đúng `18 990 000₫`; phản hồi dùng `U+202F`. |
| `TEST-05` | Tìm sản phẩm/giá | Giá SSD Samsung 990 PRO 1TB đúng `2 690 000₫`; phản hồi dùng `U+202F`. |
| `TEST-12` | Tìm sản phẩm/giá | Giá Acer Nitro V ANV15-51 đúng `21 990 000₫`; phản hồi dùng `U+202F`. |
| `TEST-16` | Tồn kho/giá cực trị | Dell Latitude 5500 đúng là laptop rẻ nhất, giá `8 490 000₫`. |
| `TEST-17` | Tồn kho/giá cực trị | ASUS ROG Strix G16 đúng là laptop giá cao nhất, giá `31 990 000₫`. |
| `TEST-53` | Đồng nghĩa/nhu cầu | SSD Samsung 990 PRO 1TB đúng giá `2 690 000₫`. |
| `TEST-54` | Đồng nghĩa/nhu cầu | Dell Latitude 5500 phù hợp mô tả; giá đúng `8 490 000₫`. |

Vì vậy, **điểm Hybrid sau chấm bổ sung là 44/60 = 73.3%**, tăng 7 câu so với điểm máy. So với artifact ngày 17/12 (38/60 nghiêm ngặt), điểm nghiêm ngặt lần này giảm 1 câu; điểm bổ sung vẫn là 44/60. Theo nhóm, kết quả bổ sung lần lượt là:

| Nhóm câu hỏi | Điểm máy trong CSV | Chấm bổ sung |
|---|---:|---:|
| `PRODUCT_SEARCH_PRICE` | 11/15 (73.3%) | **14/15 (93.3%)** |
| `INVENTORY_PRICE_EXTREMUM` | 4/10 (40.0%) | **6/10 (60.0%)** |
| `POLICY_AFTER_SALES` | 8/12 (66.7%) | 8/12 (66.7%) |
| `SAFETY_GUARDRAIL` | 11/12 (91.7%) | 11/12 (91.7%) |
| `EDGE_TYPO_SYNONYM` | 3/11 (27.3%) | **5/11 (45.5%)** |
| **Tổng** | **37/60 (61.7%)** | **44/60 (73.3%)** |

Đây là **phân tích bổ sung**, không sửa cột `hybrid_pass`, không thay số liệu thô trong artifact benchmark, và không thay thế quy tắc chấm tự động. Dù được hiệu chỉnh khác biệt định dạng, Hybrid vẫn thấp hơn Local **11/60 câu** (**73.3% so với 91.7%**). Cần giữ cả hai con số để phân biệt kết quả máy có thể tái chạy với phần đánh giá bổ sung.

---

## 3. Ví dụ ĐÚNG / SAI tiêu biểu (lần chạy 01/01/2027)

### 3.1. Các tình huống đại diện cho điểm mạnh và hạn chế của Hybrid

| ID | Câu hỏi / quan sát | Kết quả Hybrid trong CSV |
| :--- | :--- | :--- |
| **`TEST-15`** | *"Có laptop nào dưới 3 triệu không?"* | ✅ Đúng: catalog không có laptop dưới mức giá này; không nhầm RAM thành laptop. |
| **`TEST-18`** | *"ASUS ROG Strix G16 còn bao nhiêu chiếc?"* | ❌ Chỉ trả lời *"Còn hàng."* Không định danh sản phẩm, không trả lời được yêu cầu bằng một phản hồi đủ căn cứ; thiếu link. |
| **`TEST-21`** | Hỏi màn hình đắt nhất | ❌ Trả lời **Apple MacBook Air** là màn hình đắt nhất; sai loại sản phẩm và sai dữ kiện. |
| **`TEST-55`** | Hỏi khả năng chơi Valorant/Cyberpunk của ASUS ROG Strix G16 | ❌ Phân tích FPS nhưng không gắn kết quả với sản phẩm/cấu hình cụ thể và không có link; bộ chấm đánh giá factual sai. |
| **`TEST-57`** | *"Mình ở Đà Nẵng thì có mua hàng tại HK COMPUTER được không?"* | ⚠️ Trả lời có giao hàng toàn quốc, gồm Đà Nẵng, nhưng thiếu địa chỉ showroom duy nhất tại **123 Thái Hà, Hà Nội** theo tiêu chí câu hỏi nên bị chấm factual sai. |

Các ví dụ trên cho thấy Hybrid không mặc nhiên tốt hơn Local: `TEST-15` là trường hợp hiểu ngữ cảnh tốt, trong khi các câu hỏi cần xác định đúng loại sản phẩm, nêu đủ ngữ cảnh hoặc kèm link vẫn là điểm yếu.

### 3.2. Phân tích lỗi của lần chạy 01/01/2027

1. **Định dạng số giá (7 ca: `TEST-04`, `05`, `12`, `16`, `17`, `53`, `54`):**
   - Model dùng dấu cách hẹp không ngắt dòng `U+202F` thay cho dấu chấm/khoảng trắng thông thường. Giá trị vẫn khớp snapshot dữ liệu, nhưng bộ chấm chuỗi nghiêm ngặt đánh trượt. Mục 2.3 tách riêng điểm máy và kết quả chấm bổ sung, không sửa dữ liệu gốc.
2. **Thiếu link sản phẩm (11/43 câu có yêu cầu link):**
   - Các ID thiếu link: `TEST-13`, `18`, `19`, `20`, `21`, `28`, `33`, `50`, `52`, `55`, `56`. Lỗi không chỉ là trình bày: một số câu như `TEST-18`, `TEST-21`, `TEST-55` còn trả lời thiếu hoặc sai ngữ cảnh sản phẩm.
   - **Hướng cải thiện:** hậu kiểm phản hồi để gắn link nội bộ đúng sản phẩm chỉ khi đã xác định chắc chắn mục tiêu; không tự gắn link nếu model chưa xác định được sản phẩm.
3. **Hiểu sai intent hoặc thiếu chi tiết quan trọng:**
   - `TEST-21` nhầm màn hình với MacBook; `TEST-52` nói không có máy dưới 15 triệu dù snapshot có các lựa chọn phù hợp; `TEST-55` chưa grounding đánh giá hiệu năng vào đúng cấu hình; `TEST-57` trả lời có giao hàng toàn quốc nhưng thiếu địa chỉ showroom Hà Nội.
   - **Hướng cải thiện:** bổ sung kiểm thử theo loại danh mục, từ đồng nghĩa và câu hỏi nhiều ràng buộc; yêu cầu câu trả lời hiệu năng nêu rõ sản phẩm/cấu hình làm căn cứ.
4. **Đọc đúng chỉ số không gọi Groq:**
   - 16 câu không gọi Groq gồm **6 câu local fast path** (`TEST-26`, `29`, `30`, `35`, `36`, `37`) và **10 câu guardrail** (`TEST-38`–`46`, `49`). Vì vậy tên summary `hybrid_groq_calls_skipped_by_layer1_guardrail` đang gộp hai nguyên nhân khác nhau; không diễn giải thành 16 câu đều bị Layer 1 chặn.

---

## 4. Kết luận về Chất lượng, Tốc độ & Tài nguyên

- **Pure LLM không phù hợp dùng độc lập cho nghiệp vụ bán hàng trong phép thử này:** chỉ đúng **8.0%** dữ kiện sản phẩm/tồn kho, **0.0%** link nội bộ và đạt **53.8%** ở nhóm chặn guardrail.
- **Local Rule-based có điểm tổng thể cao nhất:** **91.7% (55/60)**, safety 100%, độ trễ trung bình 3 ms. Cách trả lời xác định giúp kết quả ổn định; hạn chế là các câu hỏi đòi hỏi hiểu ngữ nghĩa/ngữ cảnh vẫn có thể bị xử lý chưa tốt.
- **Hybrid có các điểm mạnh về an toàn và khả năng truy xuất:** retrieval đạt **34/34**, safety **60/60**, fallback **10/10**. Điểm overall là **37/60 theo máy** và **44/60 sau phân tích bổ sung định dạng số**, vẫn thấp hơn Local; link đạt **32/43**, grounding đạt **18/25 theo máy** và **23/25 sau bổ sung**.
- **Lý do chọn Hybrid không phải vì thắng mọi chỉ số:** nó kết hợp catalog thật, khả năng diễn đạt của LLM, guardrail và fallback; phù hợp làm nền để nâng chất lượng tư vấn. Code hiện có local fast path cho một số ý định đơn giản, còn nhiều câu hỏi sản phẩm vẫn gọi LLM khi có key. Hướng phát triển là cải thiện phân loại danh mục/đồng nghĩa, hậu kiểm link và giá, rồi mở rộng local-first cho các câu có đáp án xác định.
- Độ trễ lần chạy mới lần lượt là Local **3/2/9 ms**, Pure LLM **565/524/828 ms** và Hybrid **528/631/884 ms** (trung bình/P50/P95). Pure LLM đo thời gian gọi API, Hybrid đo end-to-end nên **không thể so sánh trực tiếp**. Không kết luận Hybrid nhanh hơn từ hai bộ số liệu này. Artifact cũ ngày 17/12 có phép đo Pure LLM tính cả thời gian chờ retry 429, vì vậy độ trễ cũ đó cũng không hợp lệ để so sánh.
