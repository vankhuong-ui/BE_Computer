package com.example.MyProject.config;

import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.entity.Useraddresses;
import com.example.MyProject.AUTH.entity.WebNotification;
import com.example.MyProject.AUTH.repository.AccountRepository;
import com.example.MyProject.AUTH.repository.UseraddressRepository;
import com.example.MyProject.AUTH.repository.WebNotificationRepository;
import com.example.MyProject.ORDER.entity.Cart;
import com.example.MyProject.ORDER.entity.OrderItem;
import com.example.MyProject.ORDER.entity.Orders;
import com.example.MyProject.ORDER.entity.Payment;
import com.example.MyProject.ORDER.repository.CartRepository;
import com.example.MyProject.ORDER.repository.OrdersRepository;
import com.example.MyProject.ORDER.repository.PaymentRepository;
import com.example.MyProject.PRODUCT.entity.Branch;
import com.example.MyProject.PRODUCT.entity.Brands;
import com.example.MyProject.PRODUCT.entity.Categories;
import com.example.MyProject.PRODUCT.entity.Inventory;
import com.example.MyProject.PRODUCT.entity.ProductImage;
import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.PRODUCT.repository.BrandsRepository;
import com.example.MyProject.PRODUCT.repository.CategoriesRepository;
import com.example.MyProject.PRODUCT.repository.InventoryRepository;
import com.example.MyProject.PRODUCT.repository.ProductImageRepository;
import com.example.MyProject.PRODUCT.repository.ProductRepository;
import com.example.MyProject.PRODUCT.service.BranchService;
import com.example.MyProject.REVIEW.entity.RepairBooking;
import com.example.MyProject.REVIEW.entity.Review;
import com.example.MyProject.REVIEW.entity.WarrantyClaim;
import com.example.MyProject.REVIEW.repository.RepairBookingRepository;
import com.example.MyProject.REVIEW.repository.ReviewRepository;
import com.example.MyProject.REVIEW.repository.WarrantyClaimRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Idempotent single-store demo dataset & multi-image catalog seeder for HK COMPUTER.
 * Can be disabled via APP_SEED_ENABLED=false (app.seed.enabled=false).
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = true)
public class DemoDataSeeder implements CommandLineRunner {

    private final AccountRepository accountRepository;
    private final UseraddressRepository useraddressRepository;
    private final PasswordEncoder passwordEncoder;
    private final BrandsRepository brandsRepository;
    private final CategoriesRepository categoriesRepository;
    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final InventoryRepository inventoryRepository;
    private final BranchService branchService;
    private final CartRepository cartRepository;
    private final OrdersRepository ordersRepository;
    private final PaymentRepository paymentRepository;
    private final ReviewRepository reviewRepository;
    private final WarrantyClaimRepository warrantyClaimRepository;
    private final RepairBookingRepository repairBookingRepository;
    private final WebNotificationRepository webNotificationRepository;

    @Value("${app.seed.force:false}")
    private boolean forceSeed;

    @Override
    @Transactional
    public void run(String... args) {
        if (!forceSeed && productRepository.count() > 0 && accountRepository.count() > 0) {
            log.info("Catalog & accounts already seeded; skipping DemoDataSeeder for fast startup (set APP_SEED_FORCE=true to re-sync).");
            return;
        }
        log.info("Synchronizing single-store catalog & sample dataset for HK COMPUTER...");
        Account admin = seedAccountIfAbsent("admin@hkcomputer.vn", "Quản trị viên HK", "Admin@123", "ADMIN");
        Account customer1 = seedAccountIfAbsent("khachhang@hkcomputer.vn", "Nguyễn Văn An", "User@123", "USER");
        Account customer2 = seedAccountIfAbsent("khach@hkcomputer.vn", "Trần Minh Hoàng", "Khach@123", "USER");

        seedCatalogGalleryAndInventory();
        seedOperationalDemoData(admin, customer1, customer2);
    }

    private Account seedAccountIfAbsent(String gmail, String accountName, String rawPassword, String role) {
        return accountRepository.findBygmail(gmail).orElseGet(() -> {
            Account account = new Account();
            account.setGmail(gmail);
            account.setAccountname(accountName);
            account.setPassword(passwordEncoder.encode(rawPassword));
            account.setEnabled(true);
            account.setRole(role);
            return accountRepository.save(account);
        });
    }

    private void seedCatalogGalleryAndInventory() {
        Categories catLaptopOffice = ensureCategory("Laptop Văn phòng & Doanh nhân", "laptop-van-phong-doanh-nhan", "LAPTOP");
        Categories catLaptopGaming = ensureCategory("Laptop Gaming & Đồ họa", "laptop-gaming-do-hoa", "LAPTOP");
        Categories catPcDesktop = ensureCategory("PC Gaming & Đồng bộ", "pc-gaming-workstation", "PC");
        Categories catMonitor = ensureCategory("Màn hình máy tính", "man-hinh-may-tinh", "PC");
        Categories catMouse = ensureCategory("Chuột máy tính", "chuot-may-tinh", "ACCESSORY");
        Categories catKeyboard = ensureCategory("Bàn phím cơ", "ban-phim-co", "ACCESSORY");
        Categories catAudio = ensureCategory("Tai nghe & Phụ kiện", "tai-nghe-phu-kien", "ACCESSORY");
        Categories catRamSsd = ensureCategory("Linh kiện RAM & SSD", "linh-kien-ram-ssd", "ACCESSORY");

        Brands brDell = ensureBrand("Dell", "dell", "#0076CE");
        Brands brAsus = ensureBrand("ASUS", "asus", "#00539B");
        Brands brLenovo = ensureBrand("Lenovo", "lenovo", "#E2231A");
        Brands brHp = ensureBrand("HP", "hp", "#0096D6");
        Brands brApple = ensureBrand("Apple", "apple", "#1D1D1F");
        Brands brAcer = ensureBrand("Acer", "acer", "#83B81A");
        Brands brMsi = ensureBrand("MSI", "msi", "#D91F26");
        Brands brLg = ensureBrand("LG", "lg", "#A50034");
        Brands brLogitech = ensureBrand("Logitech", "logitech", "#00B8FC");
        Brands brKeychron = ensureBrand("Keychron", "keychron", "#1E293B");
        Brands brKingston = ensureBrand("Kingston", "kingston", "#D4002A");
        Brands brSamsung = ensureBrand("Samsung", "samsung", "#1428A0");

        upsertProductWithGallery(new SeedProductSpec(
                brDell, catLaptopOffice,
                "Laptop Dell Latitude 7490 Core i7 — Bản Doanh Nhân Siêu Bền",
                "laptop-dell-latitude-7490",
                new BigDecimal("8990000"), 24, 16, 30,
                "CPU: Intel Core i7-8650U (4 nhân 8 luồng) | RAM: 16GB DDR4 | Ổ cứng: 512GB SSD NVMe | Card đồ họa: Intel UHD Graphics 620 | Màn hình: 14 inch FHD IPS chống chói | Pin: 60Wh sạc nhanh | Trọng lượng: 1.4 kg",
                List.of(
                        "https://hethong.24hlaptop.com/image_event/laptop-dell-latitude-7490-1741774237237.jpg",
                        "https://images.unsplash.com/photo-1588872657578-7efd1f1555ed?w=800&q=80",
                        "https://images.unsplash.com/photo-1496181133206-80ce9b88a853?w=800&q=80",
                        "https://images.unsplash.com/photo-1525547719571-a2d4ac8945e2?w=800&q=80"
                ),
                "Mẫu Laptop doanh nhân nổi bật trên Banner ưu đãi của HK COMPUTER: khung hợp kim Magie đạt chuẩn độ bền MIL-STD-810G, bàn phím gõ êm, tối ưu cho công việc văn phòng và lập trình."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brDell, catLaptopOffice,
                "Laptop Dell Latitude 5500 Core i5 — Màn 15.6 inch Kèm Phím Số",
                "laptop-dell-latitude-5500",
                new BigDecimal("8490000"), 24, 14, 27,
                "CPU: Intel Core i5-8365U | RAM: 16GB DDR4 | Ổ cứng: 512GB SSD NVMe | Card đồ họa: Intel UHD Graphics 620 | Màn hình: 15.6 inch FHD IPS chống chói | Pin: 68Wh | Trọng lượng: 1.82 kg",
                List.of(
                        "https://hethong.24hlaptop.com/image_event/laptop-dell-latitude-5500-1741774260012.jpg",
                        "https://images.unsplash.com/photo-1593642632823-8f785ba67e45?w=800&q=80",
                        "https://images.unsplash.com/photo-1588872657578-7efd1f1555ed?w=800&q=80"
                ),
                "Mẫu Laptop bán chạy trên Banner HK COMPUTER dành cho sinh viên kinh tế, kế toán và nhân sự văn phòng: màn 15.6 inch rộng rãi kèm bàn phím số riêng và đầy đủ cổng kết nối."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brAsus, catLaptopOffice,
                "Laptop ASUS Vivobook 15 OLED A1505VA i5-13500H 16GB 512GB",
                "laptop-asus-vivobook-15-oled-a1505va",
                new BigDecimal("16490000"), 24, 12, 16,
                "CPU: Intel Core i5-13500H (12 nhân 16 luồng) | RAM: 16GB DDR4 | Ổ cứng: 512GB SSD PCIe 4.0 | Card đồ họa: Intel Iris Xe | Màn hình: 15.6 inch FHD OLED 100% DCI-P3 | Pin: 50Wh sạc nhanh 65W | Trọng lượng: 1.7 kg",
                List.of(
                        "https://images.unsplash.com/photo-1496181133206-80ce9b88a853?w=800&q=80",
                        "https://images.unsplash.com/photo-1531297484001-80022131f5a1?w=800&q=80",
                        "https://images.unsplash.com/photo-1517336714731-489689fd1ca8?w=800&q=80"
                ),
                "Laptop văn phòng & sáng tạo nội dung màn hình OLED rực rỡ chuẩn điện ảnh 100% DCI-P3, vi xử lý dòng H hiệu năng cao."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brAsus, catLaptopGaming,
                "Laptop Gaming ASUS ROG Strix G16 G614JU i7-13650HX RTX 4060",
                "laptop-gaming-asus-rog-strix-g16-rtx-4060",
                new BigDecimal("31990000"), 24, 2, 14,
                "CPU: Intel Core i7-13650HX (14 nhân 20 luồng) | RAM: 16GB DDR5 4800MHz | Ổ cứng: 1TB SSD Gen4 | Card đồ họa: NVIDIA GeForce RTX 4060 8GB (140W) | Màn hình: 16 inch FHD+ 165Hz 100% sRGB | Pin: 90Wh | Trọng lượng: 2.5 kg",
                List.of(
                        "https://images.unsplash.com/photo-1603302576837-37561b2e2302?w=800&q=80",
                        "https://images.unsplash.com/photo-1525547719571-a2d4ac8945e2?w=800&q=80",
                        "https://images.unsplash.com/photo-1611078489935-0cb964de46d6?w=800&q=80",
                        "https://images.unsplash.com/photo-1542751371-adc38448a05e?w=800&q=80"
                ),
                "Chiến binh eSports & dựng phim 3D hàng đầu phân khúc với GPU RTX 4060 full TGP 140W và hệ thống tản nhiệt 3 quạt Tri-Fan mát lạnh."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brLenovo, catLaptopGaming,
                "Laptop Gaming Lenovo LOQ 15IAX9 i5-12450HX RTX 3050 6GB",
                "laptop-gaming-lenovo-loq-15iax9-rtx-3050",
                new BigDecimal("19490000"), 24, 15, 19,
                "CPU: Intel Core i5-12450HX | RAM: 16GB DDR5 | Ổ cứng: 512GB SSD NVMe | Card đồ họa: NVIDIA RTX 3050 6GB GDDR6 | Màn hình: 15.6 inch FHD IPS 144Hz 100% sRGB | Pin: 60Wh | Trọng lượng: 2.38 kg",
                List.of(
                        "https://images.unsplash.com/photo-1593642632823-8f785ba67e45?w=800&q=80",
                        "https://images.unsplash.com/photo-1603302576837-37561b2e2302?w=800&q=80",
                        "https://images.unsplash.com/photo-1611078489935-0cb964de46d6?w=800&q=80"
                ),
                "Mẫu Laptop Gaming quốc dân chuẩn màu 100% sRGB vừa chơi mượt các tựa game AAA vừa chỉnh sửa đồ họa 2D/Premiere chuẩn xác."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brApple, catLaptopOffice,
                "Apple MacBook Air 13 inch M3 16GB 256GB Chính Hãng VN/A",
                "apple-macbook-air-13-m3-16gb-256gb",
                new BigDecimal("26990000"), 12, 10, 25,
                "CPU: Apple M3 8 nhân | RAM: 16GB Unified Memory | Ổ cứng: 256GB SSD | Card đồ họa: GPU 8 nhân tích hợp | Màn hình: 13.6 inch Liquid Retina True Tone | Pin: Lên tới 18 giờ | Trọng lượng: 1.24 kg",
                List.of(
                        "https://images.unsplash.com/photo-1517336714731-489689fd1ca8?w=800&q=80",
                        "https://images.unsplash.com/photo-1611186871348-b1ce696e52c9?w=800&q=80",
                        "https://images.unsplash.com/photo-1541807084-5c52b6b3adef?w=800&q=80"
                ),
                "Phiên bản RAM 16GB tiêu chuẩn của Apple giúp đa nhiệm mượt mà hàng chục tab và ứng dụng sáng tạo, vỏ nhôm nguyên khối mỏng nhẹ."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brHp, catLaptopOffice,
                "Laptop HP Pavilion 15 eg3093TU i5-1335U 16GB 512GB",
                "laptop-hp-pavilion-15-eg3093tu",
                new BigDecimal("15290000"), 24, 14, 13,
                "CPU: Intel Core i5-1335U | RAM: 16GB DDR4 | Ổ cứng: 512GB SSD NVMe | Card đồ họa: Intel Iris Xe | Màn hình: 15.6 inch FHD IPS BrightView | Pin: 41Wh sạc nhanh | Trọng lượng: 1.74 kg",
                List.of(
                        "https://images.unsplash.com/photo-1588872657578-7efd1f1555ed?w=800&q=80",
                        "https://images.unsplash.com/photo-1496181133206-80ce9b88a853?w=800&q=80",
                        "https://images.unsplash.com/photo-1531297484001-80022131f5a1?w=800&q=80"
                ),
                "Thiết kế vỏ kim loại thanh lịch tông bạc sáng, loa tinh chỉnh Bang & Olufsen sống động cho công việc văn phòng hiện đại."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brAcer, catLaptopGaming,
                "Laptop Gaming Acer Nitro V ANV15-51 i5-13420H RTX 4050",
                "laptop-gaming-acer-nitro-v-15-rtx-4050",
                new BigDecimal("21990000"), 24, 9, 17,
                "CPU: Intel Core i5-13420H | RAM: 16GB DDR5 | Ổ cứng: 512GB SSD Gen4 | Card đồ họa: NVIDIA RTX 4050 6GB DLSS 3 | Màn hình: 15.6 inch FHD IPS 144Hz | Cổng kết nối: Thunderbolt 4 | Trọng lượng: 2.1 kg",
                List.of(
                        "https://images.unsplash.com/photo-1611078489935-0cb964de46d6?w=800&q=80",
                        "https://images.unsplash.com/photo-1603302576837-37561b2e2302?w=800&q=80",
                        "https://images.unsplash.com/photo-1525547719571-a2d4ac8945e2?w=800&q=80"
                ),
                "Trang bị công nghệ DLSS 3 Frame Generation thế hệ mới giúp tăng khung hình trong các tựa game nặng với mức giá dễ tiếp cận."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brMsi, catLaptopOffice,
                "Laptop MSI Modern 14 C13M i5-1335U 16GB 512GB Siêu Mỏng Nhẹ",
                "laptop-msi-modern-14-c13m-i5-1335u",
                new BigDecimal("12790000"), 24, 0, 21,
                "CPU: Intel Core i5-1335U | RAM: 16GB DDR4 | Ổ cứng: 512GB SSD NVMe | Card đồ họa: Intel Iris Xe | Màn hình: 14 inch FHD IPS mở phẳng 180° | Pin: 39.3Wh | Trọng lượng: 1.4 kg",
                List.of(
                        "https://images.unsplash.com/photo-1525547719571-a2d4ac8945e2?w=800&q=80",
                        "https://images.unsplash.com/photo-1496181133206-80ce9b88a853?w=800&q=80",
                        "https://images.unsplash.com/photo-1588872657578-7efd1f1555ed?w=800&q=80"
                ),
                "Ultrabook 14 inch cơ động cho sinh viên và nhân viên kinh doanh với bản lề mở 180 độ chia sẻ nội dung linh hoạt."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brAsus, catPcDesktop,
                "PC Gaming HK Titan i5-13400F / RAM 16GB / RTX 4060 8GB",
                "pc-gaming-hk-titan-i5-13400f-rtx-4060",
                new BigDecimal("18990000"), 36, 8, 20,
                "CPU: Intel Core i5-13400F (10 nhân 16 luồng) | RAM: 16GB DDR4 3600MHz RGB | Ổ cứng: 512GB SSD NVMe Gen4 | Card đồ họa: ASUS Dual RTX 4060 8GB | Bo mạch chủ: B760M Wi-Fi | Nguồn: 650W 80 Plus Bronze",
                List.of(
                        "https://images.unsplash.com/photo-1587202372775-e229f172b9d7?w=800&q=80",
                        "https://images.unsplash.com/photo-1593640408182-31c70c8268f5?w=800&q=80",
                        "https://images.unsplash.com/photo-1542751371-adc38448a05e?w=800&q=80"
                ),
                "Bộ PC lắp sẵn đi dây thẩm mỹ tại HK COMPUTER, kiểm tra tải nhiệt 24 giờ trước khi bàn giao và bảo hành linh kiện chính hãng 36 tháng."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brDell, catPcDesktop,
                "PC Đồng Bộ Văn Phòng Dell OptiPlex 7010 SFF Core i5-13500",
                "pc-dong-bo-dell-optiplex-7010-sff-i5",
                new BigDecimal("13490000"), 36, 15, 12,
                "CPU: Intel Core i5-13500 (14 nhân 20 luồng) | RAM: 16GB DDR4 | Ổ cứng: 512GB SSD NVMe | Card đồ họa: Intel UHD 770 xuất 3 màn hình | Kết nối: Wi-Fi 6 + LAN Gigabit | Kiểu dáng: Small Form Factor",
                List.of(
                        "https://images.unsplash.com/photo-1593640408182-31c70c8268f5?w=800&q=80",
                        "https://images.unsplash.com/photo-1587202372775-e229f172b9d7?w=800&q=80"
                ),
                "Máy bộ doanh nghiệp vận hành êm ái 24/7, tiết kiệm diện tích bàn làm việc và độ ổn định cao cho doanh nghiệp."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brLg, catMonitor,
                "Màn Hình Gaming LG UltraGear 27GS60F-B 27 inch FHD IPS 180Hz 1ms",
                "man-hinh-lg-ultragear-27gs60f-27-180hz",
                new BigDecimal("3890000"), 24, 22, 26,
                "Kích thước: 27 inch phẳng | Độ phân giải: Full HD (1920x1080) | Tấm nền: Fast IPS 99% sRGB | Tần số quét: 180Hz · 1ms GtG | Công nghệ: HDR10 · G-Sync Compatible | Cổng kết nối: HDMI 2.0, DisplayPort 1.4",
                List.of(
                        "https://images.unsplash.com/photo-1527443224154-c4a3942d3acf?w=800&q=80",
                        "https://images.unsplash.com/photo-1547119957-637f8679db1e?w=800&q=80",
                        "https://images.unsplash.com/photo-1585792180666-f7347c490ee2?w=800&q=80"
                ),
                "Màn hình gaming 180Hz siêu mượt kết hợp chuẩn màu 99% sRGB rực rỡ cho cả game thủ lẫn làm việc đa màn hình."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brDell, catMonitor,
                "Màn Hình Đồ Họa Dell UltraSharp U2424H 24 inch FHD IPS 120Hz USB-C",
                "man-hinh-dell-ultrasharp-u2424h-24-120hz",
                new BigDecimal("6190000"), 36, 11, 13,
                "Kích thước: 24 inch viền mỏng InfinityEdge | Độ phân giải: Full HD (1920x1080) | Tấm nền: IPS 100% sRGB Delta E < 2 | Tần số quét: 120Hz ComfortView Plus | Chân đế: Xoay dọc 90° nâng hạ | Cổng kết nối: HDMI, DP, Hub USB-C",
                List.of(
                        "https://images.unsplash.com/photo-1547119957-637f8679db1e?w=800&q=80",
                        "https://images.unsplash.com/photo-1527443224154-c4a3942d3acf?w=800&q=80",
                        "https://images.unsplash.com/photo-1585792180666-f7347c490ee2?w=800&q=80"
                ),
                "Dòng UltraSharp cân màu sẵn từ nhà máy kèm cảm biến ánh sáng bảo vệ mắt ComfortView Plus thế hệ mới."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brLogitech, catMouse,
                "Chuột Không Dây Gaming Logitech G304 Lightspeed",
                "chuot-khong-day-logitech-g304-lightspeed",
                new BigDecimal("790000"), 24, 35, 55,
                "Kết nối: Không dây Lightspeed 2.4GHz (1ms) | Cảm biến: HERO 12.000 DPI | Số nút bấm: 6 nút lập trình | Thời lượng pin: 250 giờ (1 viên AA) | Trọng lượng: 99g",
                List.of(
                        "https://images.unsplash.com/photo-1527864550417-7fd91fc51a46?w=700&q=80",
                        "https://images.unsplash.com/photo-1615663245857-ac93bb7c39e7?w=700&q=80",
                        "https://images.unsplash.com/photo-1563297007-0686b7003af7?w=700&q=80"
                ),
                "Chuột không dây Logitech G304 Lightspeed độ trễ 1ms siêu nhạy, thiết kế gọn nhẹ phù hợp cả làm việc văn phòng và chơi game."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brKeychron, catKeyboard,
                "Bàn Phím Cơ Không Dây Keychron K8 Pro QMK/VIA Khung Nhôm RGB",
                "ban-phim-co-keychron-k8-pro-rgb",
                new BigDecimal("2190000"), 12, 16, 24,
                "Layout: TKL 87 phím (Hỗ trợ Mac & Windows) | Kết nối: Bluetooth 5.1 & USB Type-C | Switch: Gateron G Pro Hot-swap | Keycap: PBT Double-shot | Đèn nền: LED RGB Nam Mạch | Khung vỏ: Viền nhôm CNC + Foam tiêu âm",
                List.of(
                        "https://images.unsplash.com/photo-1587829741301-dc798b83add3?w=700&q=80",
                        "https://images.unsplash.com/photo-1595225476474-87563907a212?w=700&q=80",
                        "https://images.unsplash.com/photo-1618384887929-16ec33fab9ef?w=700&q=80"
                ),
                "Bàn phím cơ TKL không dây custom sẵn lót tiêu âm êm ái, tương thích hoàn hảo với cả macOS và Windows."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brLogitech, catAudio,
                "Tai Nghe Chụp Tai Không Dây Logitech G435 Lightspeed & Bluetooth",
                "tai-nghe-khong-day-logitech-g435-lightspeed",
                new BigDecimal("1350000"), 24, 18, 19,
                "Kết nối: Lightspeed USB 2.4GHz & Bluetooth | Màng loa: 40mm tương thích Dolby Atmos | Micro: Kép tạo chùm sóng khử ồn | Thời lượng pin: 18 giờ | Trọng lượng: Siêu nhẹ 165g",
                List.of(
                        "https://images.unsplash.com/photo-1505740420928-5e560c06d30e?w=700&q=80",
                        "https://images.unsplash.com/photo-1583394838336-acd977736f90?w=700&q=80",
                        "https://images.unsplash.com/photo-1484704849700-f032a568e944?w=700&q=80"
                ),
                "Tai nghe không dây siêu nhẹ chỉ 165g đeo êm suốt ngày dài cho họp trực tuyến, học tập và giải trí đa thiết bị."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brKingston, catRamSsd,
                "RAM Laptop Kingston Fury Impact 16GB DDR5 5600MHz",
                "ram-laptop-kingston-fury-impact-16gb-ddr5-5600",
                new BigDecimal("1450000"), 36, 28, 35,
                "Dung lượng: 16GB (1x16GB) | Chuẩn RAM: DDR5 SODIMM (Laptop) | Tốc độ Bus: 5600MHz | Độ trễ: CL40 Plug N Play | Điện áp: 1.1V tiết kiệm pin",
                List.of(
                        "https://images.unsplash.com/photo-1562976540-1502c2145186?w=700&q=80",
                        "https://images.unsplash.com/photo-1591799264318-7e6ef8ddb7ea?w=700&q=80"
                ),
                "Nâng cấp đa nhiệm mượt mà cho Laptop Gaming & Đồ họa đời mới, miễn phí công lắp đặt trong ngày tại showroom HK COMPUTER."
        ));

        upsertProductWithGallery(new SeedProductSpec(
                brSamsung, catRamSsd,
                "Ổ Cứng SSD Samsung 990 PRO 1TB M.2 NVMe PCIe Gen4",
                "ssd-samsung-990-pro-1tb-nvme-gen4",
                new BigDecimal("2690000"), 36, 24, 39,
                "Dung lượng: 1TB | Chuẩn giao tiếp: M.2 2280 PCIe Gen4 x4 NVMe 2.0 | Tốc độ đọc: 7.450 MB/s | Tốc độ ghi: 6.900 MB/s | Độ bền TBW: 600 TBW",
                List.of(
                        "https://images.unsplash.com/photo-1597872200969-2b65d56bd16b?w=700&q=80",
                        "https://images.unsplash.com/photo-1531492746076-161ca9bcad58?w=700&q=80"
                ),
                "Ổ cứng SSD NVMe tốc độ cao hàng đầu cho Laptop & PC, hỗ trợ chuyển hệ điều hành Windows miễn phí khi nâng cấp tại cửa hàng."
        ));
    }

    private void upsertProductWithGallery(SeedProductSpec spec) {
        Products p = productRepository.findBySlug(spec.slug())
                .or(() -> productRepository.findByNameProduct(spec.name()))
                .map(existing -> {
                    boolean changed = false;
                    if (existing.getWarrantyMonths() == null || !existing.getWarrantyMonths().equals(spec.warrantyMonths())) {
                        existing.setWarrantyMonths(spec.warrantyMonths());
                        changed = true;
                    }
                    if (existing.getSpecs() == null || !existing.getSpecs().contains(":") || existing.getSpecs().contains("chi nhánh")) {
                        existing.setSpecs(spec.specs());
                        changed = true;
                    }
                    if (existing.getDescription() != null && (existing.getDescription().contains("chi nhánh") || existing.getDescription().contains("lấy liền"))) {
                        existing.setDescription(spec.description());
                        changed = true;
                    }
                    if (existing.getImage() == null || existing.getImage().isBlank()) {
                        existing.setImage(spec.images().get(0));
                        changed = true;
                    }
                    return changed ? productRepository.save(existing) : existing;
                })
                .orElseGet(() -> {
                    Products created = new Products();
                    created.setBrands(spec.brand());
                    created.setCategories(spec.category());
                    created.setNameProduct(spec.name());
                    created.setSlug(spec.slug());
                    created.setPrice(spec.price());
                    created.setWarrantyMonths(spec.warrantyMonths());
                    created.setSpecs(spec.specs());
                    created.setImage(spec.images().get(0));
                    created.setDescription(spec.description());
                    return productRepository.save(created);
                });

        List<ProductImage> currentImages = productImageRepository.findByProduct_IdOrderBySortOrderAscIdAsc(p.getId());
        if (currentImages.size() <= 1 && spec.images().size() > 1) {
            productImageRepository.deleteByProductId(p.getId());
            for (int i = 0; i < spec.images().size(); i++) {
                productImageRepository.save(ProductImage.builder()
                        .product(p)
                        .imageUrl(spec.images().get(i))
                        .sortOrder(i)
                        .build());
            }
        }

        Branch primaryBranch = branchService.getPrimaryBranch();
        inventoryRepository.findByProducts_IdAndBranch_Id(p.getId(), primaryBranch.getId()).orElseGet(() -> {
            Inventory inv = new Inventory();
            inv.setProducts(p);
            inv.setBranch(primaryBranch);
            inv.setSoluong(spec.stock());
            inv.setSelled(spec.selled());
            return inventoryRepository.save(inv);
        });
    }

    private void seedOperationalDemoData(Account admin, Account customer1, Account customer2) {
        if (customer1 == null) return;

        Useraddresses addr1 = ensureAddress(customer1,
                "Nguyễn Văn An", "0912345678",
                "Số 18 Hoàng Quốc Việt, Q. Cầu Giấy, Hà Nội", true);
        ensureAddress(customer1,
                "Nguyễn Văn An (Cơ quan)", "0912345678",
                "Tòa nhà Keangnam Landmark, đường Phạm Hùng, Q. Nam Từ Liêm, Hà Nội", false);

        Useraddresses addr2 = customer2 != null
                ? ensureAddress(customer2,
                "Trần Minh Hoàng", "0987654321",
                "Số 88 Nguyễn Văn Linh, Q. Hải Châu, Đà Nẵng", true)
                : addr1;

        Products dell7490 = productRepository.findBySlug("laptop-dell-latitude-7490").orElse(null);
        Products dell5500 = productRepository.findBySlug("laptop-dell-latitude-5500").orElse(null);
        Products asusOled = productRepository.findBySlug("laptop-asus-vivobook-15-oled-a1505va").orElse(null);
        Products hpPav = productRepository.findBySlug("laptop-hp-pavilion-15-eg3093tu").orElse(null);
        Products pcTitan = productRepository.findBySlug("pc-gaming-hk-titan-i5-13400f-rtx-4060").orElse(null);
        Products monLg = productRepository.findBySlug("man-hinh-lg-ultragear-27gs60f-27-180hz").orElse(null);
        Products mouse = productRepository.findBySlug("chuot-khong-day-logitech-g304-lightspeed").orElse(null);
        Products keyK8 = productRepository.findBySlug("ban-phim-co-keychron-k8-pro-rgb").orElse(null);
        Products ssd990 = productRepository.findBySlug("ssd-samsung-990-pro-1tb-nvme-gen4").orElse(null);

        if (cartRepository.findByAccountId(customer1.getId()).isEmpty() && dell5500 != null && mouse != null) {
            cartRepository.save(new Cart(null, dell5500, customer1, 1));
            cartRepository.save(new Cart(null, mouse, customer1, 1));
        }

        LocalDateTime now = LocalDateTime.now();

        if (ordersRepository.count() == 0) {
            Orders o1 = null;
            if (dell7490 != null && mouse != null) {
                o1 = createSampleOrder(addr1, "HOME_DELIVERY", "COMPLETED",
                        now.minusDays(5), List.of(dell7490, mouse), List.of(1, 1));
                saveSamplePayment(o1, "VQ_DEMO_1001", "SEPAY", o1.getTotalAmount(), "SUCCESS", "00", now.minusDays(5));

                reviewRepository.save(Review.builder()
                        .order(o1).product(dell7490).rating(5)
                        .comment("Máy Dell Latitude 7490 vỏ magie cực chắc chắn, bàn phím gõ rất êm, giao nhanh trong ngày và tự động kích hoạt bảo hành điện tử!")
                        .build());
                reviewRepository.save(Review.builder()
                        .order(o1).product(mouse).rating(5)
                        .comment("Chuột G304 nhạy, cầm vừa tay, cửa hàng đóng gói chống sốc rất kỹ.")
                        .build());
            }

            Orders o2 = null;
            if (dell5500 != null) {
                List<Products> o2Products = monLg != null ? List.of(dell5500, monLg) : List.of(dell5500);
                List<Integer> o2Qty = monLg != null ? List.of(1, 1) : List.of(1);
                o2 = createSampleOrder(addr1, "STORE_PICKUP", "COMPLETED",
                        now.minusDays(3), o2Products, o2Qty);
                saveSamplePayment(o2, "VNP_DEMO_2002", "VNPAY", o2.getTotalAmount(), "SUCCESS", "00", now.minusDays(3));

                reviewRepository.save(Review.builder()
                        .order(o2).product(dell5500).rating(4)
                        .comment("Màn hình 15.6 inch sắc nét kèm phím số kế toán rất tiện, đến nhận máy trực tiếp tại showroom 123 Thái Hà được hỗ trợ cài đặt chu đáo.")
                        .build());
            }

            Orders o3 = null;
            if (pcTitan != null && monLg != null) {
                o3 = createSampleOrder(addr2, "HOME_DELIVERY", "COMPLETED",
                        now.minusDays(2), List.of(pcTitan, monLg), List.of(1, 1));
                saveSamplePayment(o3, "VQ_DEMO_1003", "SEPAY", o3.getTotalAmount(), "SUCCESS", "00", now.minusDays(2));

                reviewRepository.save(Review.builder()
                        .order(o3).product(pcTitan).rating(5)
                        .comment("Bộ PC HK Titan đi dây gọn đẹp, chiến mượt mọi tựa game, đóng thùng xốp gửi chuyển phát toàn quốc rất an toàn.")
                        .build());
                reviewRepository.save(Review.builder()
                        .order(o3).product(monLg).rating(5)
                        .comment("Màn LG 27 inch 180Hz màu lên tươi, tần số quét cao làm việc lẫn giải trí đều mượt.")
                        .build());
            }

            if (keyK8 != null && ssd990 != null) {
                Orders o4 = createSampleOrder(addr1, "HOME_DELIVERY", "COMPLETED",
                        now.minusHours(12), List.of(keyK8, ssd990), List.of(1, 1));
                saveSamplePayment(o4, "VNP_DEMO_2004", "VNPAY", o4.getTotalAmount(), "SUCCESS", "00", now.minusHours(12));

                reviewRepository.save(Review.builder()
                        .order(o4).product(ssd990).rating(5)
                        .comment("Ổ SSD Samsung 990 PRO tốc độ đọc ghi cực nhanh, kỹ thuật viên HK COMPUTER hỗ trợ chuyển Windows rất nhiệt tình.")
                        .build());
            }

            if (asusOled != null) {
                Orders o5 = createSampleOrder(addr2, "HOME_DELIVERY", "COMPLETED",
                        now.minusDays(1), List.of(asusOled), List.of(1));
                saveSamplePayment(o5, "VQ_DEMO_1005", "SEPAY", o5.getTotalAmount(), "SUCCESS", "00", now.minusDays(1));
            }

            if (hpPav != null) {
                createSampleOrder(addr2, "HOME_DELIVERY", "CANCELLED",
                        now.minusDays(4), List.of(hpPav), List.of(1));
            }

            if (warrantyClaimRepository.count() == 0) {
                if (o1 != null && mouse != null) {
                    warrantyClaimRepository.save(WarrantyClaim.builder()
                            .order(o1).product(mouse).account(customer1).unitNumber(1)
                            .serialCode("BH-" + o1.getId() + "-" + mouse.getId() + "-1")
                            .issueType("Kiểm tra đầu thu USB Lightspeed")
                            .description("Đầu thu USB đôi lúc nhận chập chờn trên cổng USB 3.0, nhờ kỹ thuật kiểm tra bảo hành.")
                            .contactPhone("0912345678")
                            .status("PENDING")
                            .warrantyMonths(24)
                            .warrantyExpireDate(o1.getPaidAt().plusMonths(24))
                            .build());
                }
                if (o2 != null && dell5500 != null) {
                    warrantyClaimRepository.save(WarrantyClaim.builder()
                            .order(o2).product(dell5500).account(customer1).unitNumber(1)
                            .serialCode("BH-" + o2.getId() + "-" + dell5500.getId() + "-1")
                            .issueType("Quạt tản nhiệt kêu nhẹ khi tải nặng")
                            .description("Khi chạy bảng tính nặng quạt tản nhiệt phát tiếng rè nhẹ, nhờ trung tâm bảo hành kiểm tra.")
                            .contactPhone("0912345678")
                            .status("REPAIRING")
                            .adminNote("Đã tiếp nhận máy tại trung tâm bảo hành 123 Thái Hà, KTV đang vệ sinh cụm quạt và tra keo MX-4.")
                            .warrantyMonths(24)
                            .warrantyExpireDate(o2.getPaidAt().plusMonths(24))
                            .build());
                }
                if (o3 != null && pcTitan != null && customer2 != null) {
                    warrantyClaimRepository.save(WarrantyClaim.builder()
                            .order(o3).product(pcTitan).account(customer2).unitNumber(1)
                            .serialCode("BH-" + o3.getId() + "-" + pcTitan.getId() + "-1")
                            .issueType("Cập nhật BIOS & đồng bộ LED ARGB")
                            .description("Nhờ kỹ thuật cập nhật BIOS mới nhất và căn chỉnh đồng bộ màu quạt ARGB.")
                            .contactPhone("0987654321")
                            .status("COMPLETED")
                            .adminNote("Đã cập nhật BIOS ổn định, kiểm tra tải nhiệt 2 giờ mát 62°C và bàn giao lại khách.")
                            .warrantyMonths(36)
                            .warrantyExpireDate(o3.getPaidAt().plusMonths(36))
                            .build());
                }
            }
        }

        if (repairBookingRepository.count() == 0) {
            repairBookingRepository.save(RepairBooking.builder()
                    .account(customer1)
                    .customerName("Nguyễn Văn An")
                    .customerPhone("0912345678")
                    .customerEmail(customer1.getGmail())
                    .serviceMethod("AT_STORE")
                    .deviceModel("Dell XPS 13 9310")
                    .serviceType("Vệ sinh & Tra keo tản nhiệt (150.000đ)")
                    .issueDescription("Máy nóng ở khu vực bàn phím khi họp trực tuyến, cần vệ sinh và tra keo tản nhiệt trong ngày.")
                    .appointmentDate(now.plusDays(1).toLocalDate().toString())
                    .appointmentTime("09:30 - 11:00")
                    .status("PENDING")
                    .build());

            repairBookingRepository.save(RepairBooking.builder()
                    .account(customer1)
                    .customerName("Nguyễn Văn An")
                    .customerPhone("0912345678")
                    .customerEmail(customer1.getGmail())
                    .serviceMethod("AT_STORE")
                    .deviceModel("MacBook Pro M1 14 inch")
                    .serviceType("Kiểm tra lỗi tổng quát (Miễn phí)")
                    .issueDescription("Pin tụt nhanh hơn bình thường, cần đo dung lượng cell pin và tư vấn thay mới trong ngày.")
                    .appointmentDate(now.plusDays(2).toLocalDate().toString())
                    .appointmentTime("14:00 - 15:30")
                    .status("IN_PROGRESS")
                    .adminNote("KTV Huy đang đo chu kỳ pin và kiểm tra dòng sạc USB-C tại cửa hàng.")
                    .build());

            repairBookingRepository.save(RepairBooking.builder()
                    .account(customer2)
                    .customerName("Trần Minh Hoàng")
                    .customerPhone("0987654321")
                    .customerEmail(customer2 != null ? customer2.getGmail() : null)
                    .serviceMethod("AT_HOME")
                    .homeAddress("Số 25 Láng Hạ, Q. Ba Đình, Hà Nội")
                    .deviceModel("PC Workstation Đồ họa Core i7")
                    .serviceType("Nâng cấp RAM / Ổ cứng SSD")
                    .issueDescription("Nhờ kỹ thuật viên qua văn phòng lắp thêm ổ SSD Samsung 1TB và chuyển hệ điều hành.")
                    .appointmentDate(now.plusDays(1).toLocalDate().toString())
                    .appointmentTime("15:30 - 17:30")
                    .status("CONFIRMED")
                    .adminNote("Đã phân công KTV Phong liên hệ trước 30 phút khi di chuyển.")
                    .build());
        }

        if (webNotificationRepository.count() == 0) {
            webNotificationRepository.save(WebNotification.builder()
                    .account(customer1)
                    .type("PAYMENT")
                    .title("Thanh toán thành công đơn hàng")
                    .message("Giao dịch mua Bàn phím Keychron K8 Pro & SSD Samsung 990 PRO đã hoàn tất. Bảo hành điện tử 12-36 tháng đã được kích hoạt.")
                    .targetUrl("order.html")
                    .read(false)
                    .createdAt(now.minusHours(12))
                    .build());
            webNotificationRepository.save(WebNotification.builder()
                    .account(customer1)
                    .type("WARRANTY")
                    .title("Cập nhật phiếu bảo hành Dell Latitude 5500")
                    .message("Trung tâm kỹ thuật HK COMPUTER đang vệ sinh cụm quạt tản nhiệt và tra keo MX-4 cho thiết bị của bạn.")
                    .targetUrl("warranty.html")
                    .read(false)
                    .createdAt(now.minusHours(3))
                    .build());
            if (admin != null) {
                webNotificationRepository.save(WebNotification.builder()
                        .account(admin)
                        .type("ORDER")
                        .title("Báo cáo đơn hàng & bảo hành mới")
                        .message("Hệ thống ghi nhận các giao dịch chuyển khoản VietQR / VNPay hoàn tất và 1 phiếu bảo hành đang chờ xử lý.")
                        .targetUrl("admin-orders.html")
                        .read(false)
                        .createdAt(now.minusHours(2))
                        .build());
            }
        }
    }

    private Useraddresses ensureAddress(Account account, String username, String phone, String address, boolean isDefault) {
        List<Useraddresses> existing = useraddressRepository.findByAccountId(account.getId());
        for (Useraddresses ua : existing) {
            if (address.equalsIgnoreCase(ua.getAddress())) {
                return ua;
            }
        }
        Useraddresses ua = new Useraddresses();
        ua.setAccount(account);
        ua.setUsername(username);
        ua.setPhone(phone);
        ua.setAddress(address);
        ua.setDefaultaddress(isDefault && existing.isEmpty());
        return useraddressRepository.save(ua);
    }

    private Orders createSampleOrder(
            Useraddresses addr, String fulfillmentType, String status,
            LocalDateTime createdAt, List<Products> products, List<Integer> quantities
    ) {
        Branch primaryBranch = branchService.getPrimaryBranch();
        Orders order = new Orders();
        order.setUseraddresses(addr);
        order.setFulfillmentType(fulfillmentType);
        if ("STORE_PICKUP".equalsIgnoreCase(fulfillmentType)) {
            order.setPickupBranch(primaryBranch);
        }
        order.setReceiverName(addr.getUsername());
        order.setReceiverPhone(addr.getPhone());
        order.setStatus(status);
        order.setCreatedAt(createdAt);
        if ("COMPLETED".equals(status)) {
            order.setPaidAt(createdAt);
        }

        BigDecimal total = BigDecimal.ZERO;
        List<OrderItem> items = new ArrayList<>();
        for (int i = 0; i < products.size(); i++) {
            Products p = products.get(i);
            int q = quantities.get(i);
            total = total.add(p.getPrice().multiply(BigDecimal.valueOf(q)));

            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setProducts(p);
            item.setBranch(primaryBranch);
            item.setQuantity(q);
            item.setPrice(p.getPrice());
            items.add(item);
        }
        order.setTotalAmount(total);
        order.setOrderItems(items);
        return ordersRepository.save(order);
    }

    private void saveSamplePayment(
            Orders order, String txId, String gateway, BigDecimal amount,
            String status, String code, LocalDateTime createdAt
    ) {
        paymentRepository.save(Payment.builder()
                .order(order)
                .transactionId(txId)
                .paymentGateway(gateway)
                .amount(amount)
                .status(status)
                .responseCode(code)
                .createdAt(createdAt)
                .build());
    }

    private Categories ensureCategory(String name, String slug, String groupType) {
        return categoriesRepository.findBySlugIgnoreCase(slug)
                .or(() -> categoriesRepository.findByNameCategoriesIgnoreCase(name))
                .map(c -> {
                    if (!groupType.equalsIgnoreCase(c.getGroupType())) {
                        c.setGroupType(groupType);
                        return categoriesRepository.save(c);
                    }
                    return c;
                })
                .orElseGet(() -> {
                    Categories c = new Categories();
                    c.setNameCategories(name);
                    c.setSlug(slug);
                    c.setGroupType(groupType);
                    return categoriesRepository.save(c);
                });
    }

    private Brands ensureBrand(String name, String slug, String brandColor) {
        String svgLogo = buildBrandSvgDataUri(name, brandColor);
        return brandsRepository.findByNameBrandsIgnoreCase(name)
                .map(b -> {
                    if (b.getLogo() == null || b.getLogo().isBlank()) {
                        b.setLogo(svgLogo);
                        return brandsRepository.save(b);
                    }
                    return b;
                })
                .orElseGet(() -> {
                    Brands b = new Brands();
                    b.setNameBrands(name);
                    b.setSlug(slug);
                    b.setLogo(svgLogo);
                    return brandsRepository.save(b);
                });
    }

    private String buildBrandSvgDataUri(String label, String hexColor) {
        String svg = "<svg xmlns='http://www.w3.org/2000/svg' width='160' height='56' viewBox='0 0 160 56'>"
                + "<rect width='160' height='56' rx='10' fill='#FFFFFF' stroke='#E2E8F0' stroke-width='2'/>"
                + "<text x='80' y='35' text-anchor='middle' font-family='Arial,sans-serif' font-weight='800' font-size='21' fill='"
                + hexColor + "'>" + label.toUpperCase() + "</text></svg>";
        return "data:image/svg+xml;utf8," + URLEncoder.encode(svg, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private record SeedProductSpec(
            Brands brand,
            Categories category,
            String name,
            String slug,
            BigDecimal price,
            int warrantyMonths,
            int stock,
            int selled,
            String specs,
            List<String> images,
            String description
    ) {
    }
}
