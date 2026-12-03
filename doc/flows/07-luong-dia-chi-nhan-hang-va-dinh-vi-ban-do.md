# Luồng 07 — Quản Lý Địa Chỉ Nhận Hàng, Hành Chính 3 Cấp & Định Vị Bản Đồ

Tài liệu này mô tả chi tiết luồng thiết lập địa chỉ giao hàng thông minh trên cả Sổ địa chỉ cá nhân (`profile.html`), biểu mẫu thêm nhanh khi Thanh toán (`checkout.html`), tiện ích lấy vị trí sửa chữa tận nơi và cơ chế lưu trữ tọa độ an toàn trong PostgreSQL.

---

## 1. Các thành phần tham gia trong Code

- **Backend (`AUTH` & `ORDER` modules):**
  - `AUTH/controller/UseradressController.java` — các API `/api/useraddresses/user`, `/create`, `/{id}/update`, `/{id}/delete`.
  - `AUTH/service/impl/UseraddressServiceImpl.java` — chuẩn hóa dữ liệu, giới hạn tối đa 5 địa chỉ/tài khoản, gộp địa chỉ trùng, kiểm tra miền tọa độ `(latitude, longitude)` và chống IDOR.
  - `AUTH/entity/Useraddresses.java`, `UseraddressRequest.java`, `UseraddressResponse.java`, `common/PhoneValidator.java`.
  - `src/main/resources/db/migration/V24__add_delivery_address_coordinates.sql` — bổ sung cột `latitude`, `longitude` (`DOUBLE PRECISION`) kèm `CHECK CONSTRAINT` miền giá trị.
  - `ORDER/service/impl/OrdersServiceImpl.java` — gắn địa chỉ giao hàng vào đơn `HOME_DELIVERY` và chặn đổi địa chỉ khi đơn không còn ở trạng thái `UNPAID`.
- **Frontend (`FE_Computer`):**
  - `assets/data/vn-divisions.json` — bộ dữ liệu hành chính tĩnh cục bộ gồm đủ **63 Tỉnh/Thành phố, 705 Quận/Huyện và hơn 10.600 Phường/Xã** tại Việt Nam.
  - `assets/js/vn-admin-divisions.js` — tải/sắp xếp danh mục hành chính, chuẩn hóa chuỗi địa chỉ (`composeFullVietnamAddress`), tách ngược địa chỉ đã lưu khi sửa (`parseExistingVietnamAddress`) và khớp tọa độ GPS về Tỉnh/Quận/Phường (`matchGeocodeToDivisions`).
  - `assets/js/address-map-picker.js` & `assets/css/address-map-picker.css` — giao diện chọn địa chỉ hợp nhất (nút GPS 1 chạm, 3 cấp Tỉnh/Quận/Phường, ô Số nhà chống ghi đè, bản đồ Leaflet/OpenStreetMap thu gọn có gợi ý tìm kiếm tại Việt Nam và tiện ích `attachInlineGpsAutoFill`).
  - `profile.html`, `checkout.html`, `index.html` (`home-repair.js`), `assets/js/quick-repair-modal.js`.

---

## 2. Sơ đồ luồng chọn địa chỉ & định vị GPS / Bản đồ

```mermaid
flowchart TD
    A["Mở form Thêm / Sửa địa chỉ (profile.html hoặc checkout.html)"] --> B{"Cách nhập địa chỉ?"}
    B -->|"1 chạm: Dùng vị trí hiện tại"| C["navigator.geolocation -> Lấy (lat, lng)"]
    C --> D["Gọi song song Photon Reverse + BigDataCloud (vi)"]
    D --> E["matchGeocodeToDivisions -> Tự chọn khớp Tỉnh/Thành, Quận/Huyện, Phường/Xã"]
    B -->|"Thủ công: Chọn 3 cấp"| F["Chọn Tỉnh/Thành -> Quận/Huyện -> Phường/Xã từ vn-divisions.json"]
    F --> G["Nếu mở bản đồ: Tự dịch chuyển tâm bản đồ về Phường/Xã vừa chọn"]
    E & G --> H["Nhập / kiểm tra ô riêng: Số nhà, ngõ/ngách, tên đường, tòa nhà"]
    H --> I{"Đã có số nhà sẵn khi ghim lại bản đồ?"}
    I -->|"Chưa có"| J["Tự điền tên đường gợi ý vào ô chi tiết"]
    I -->|"Đã có"| K["Giữ nguyên số nhà của khách & hiện thanh gợi ý nút [Áp dụng]"]
    J & K --> L["composeFullVietnamAddress -> Hiển thị Xem trước địa chỉ hoàn chỉnh"]
    L --> M["POST / PUT /api/useraddresses kèm address + latitude + longitude"]
```

---

## 3. Chi tiết kỹ thuật nổi bật ở Frontend

1. **Dữ liệu hành chính cục bộ 0 độ trễ (`vn-divisions.json`):**
   - Dữ liệu 63 Tỉnh/Thành được đóng gói tĩnh ngay trong dự án Frontend (~220 KB raw / ~38 KB nén gzip), giúp tải tức thì, không phát sinh lỗi CORS và không phụ thuộc trạng thái hoạt động của API hành chính bên thứ ba.
   - 5 thành phố trực thuộc Trung ương (Hà Nội, TP.HCM, Đà Nẵng, Hải Phòng, Cần Thơ) được ghim lên đầu danh sách; các tỉnh còn lại sắp xếp chuẩn bảng chữ cái tiếng Việt (`Intl.Collator('vi')`).
2. **Xử lý thông minh dữ liệu địa lý Việt Nam từ OpenStreetMap:**
   - Khi định vị ngược (`reverseGeocodeVietnam`), dữ liệu OpenStreetMap/Photon tại Việt Nam đôi khi đặt tên *Phường/Xã* trực tiếp vào trường `district` mà khuyết tên *Quận/Huyện*.
   - Hàm `matchGeocodeToDivisions` tự động quét cây hành chính của Tỉnh/Thành tương ứng để suy ra đồng thời cả **Quận/Huyện** lẫn **Phường/Xã** chính xác.
3. **Chống mất dữ liệu người dùng & Tách ngược khi chỉnh sửa:**
   - Ô *Số nhà, ngõ/ngách, tên đường* hoạt động độc lập với ghim bản đồ: kéo lại ghim chỉ cập nhật `(latitude, longitude)` và gợi ý tên đường qua chip xác nhận chứ không xóa số nhà khách đã gõ.
   - Khi bấm **Sửa** địa chỉ cũ, `parseExistingVietnamAddress` phân tích chuỗi từ phải sang trái để khôi phục đúng Tỉnh/Thành, Quận/Huyện, Phường/Xã vào 3 dropdown và trả phần số nhà/ngõ còn lại vào ô chi tiết.
4. **Tìm kiếm địa điểm giới hạn trong Việt Nam & Tiện ích Sửa tận nơi:**
   - Ô tìm kiếm trong khung bản đồ giới hạn vùng tọa độ lãnh thổ Việt Nam (`bbox=102.1,8.1,109.5,23.4`) và hiển thị danh sách tối đa 5 địa điểm gợi ý (autocomplete).
   - Các biểu mẫu đặt lịch sửa chữa tận nơi (`AT_HOME`) tại trang chủ và modal đặt lịch nhanh cũng dùng chung hàm `attachInlineGpsAutoFill` để điền nhanh địa chỉ bằng 1 chạm.

---

## 4. Ràng buộc toàn vẹn & Bảo mật ở Backend / Database

- **Chuẩn hóa số điện thoại:** Bắt buộc khớp biểu thức chính quy Việt Nam `^0\d{9}$` qua `PhoneValidator.validateAndNormalize(...)`.
- **Ràng buộc cặp tọa độ (`V24` & `UseraddressServiceImpl`):**
  - Tọa độ là tùy chọn (`NULL` nếu khách chỉ chọn Tỉnh/Quận/Phường mà không ghim bản đồ), nhưng nếu gửi thì **bắt buộc có đủ cả `latitude` và `longitude`**.
  - Kiểm tra ở cả tầng Service lẫn `CHECK CONSTRAINT` trong PostgreSQL: `latitude BETWEEN -90 AND 90` và `longitude BETWEEN -180 AND 180`.
- **Giới hạn & Chống trùng lặp:**
  - Tối đa **5 địa chỉ** trên mỗi tài khoản. Nếu khách thêm mới một địa chỉ trùng khớp họ tên, SĐT và chuỗi địa chỉ với bản ghi sẵn có, hệ thống tự động cập nhật tọa độ/cờ mặc định trên bản ghi cũ thay vì tạo bản ghi trùng.
- **Bảo vệ quyền sở hữu (Chống IDOR):**
  - Mọi thao tác xem, sửa, xóa địa chỉ và đặt đơn giao tận nơi đều đối chiếu `findByIdAndAccountId(addressId, currentAccount.getId())` dựa trên Access Token hiện hành.
