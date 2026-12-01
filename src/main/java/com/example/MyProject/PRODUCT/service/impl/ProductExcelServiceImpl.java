package com.example.MyProject.PRODUCT.service.impl;

import com.example.MyProject.PRODUCT.dto.product.response.ExcelImportError;
import com.example.MyProject.PRODUCT.dto.product.response.ProductExcelImportResult;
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
import com.example.MyProject.PRODUCT.service.ProductExcelService;
import com.example.MyProject.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class ProductExcelServiceImpl implements ProductExcelService {

    private static final Set<String> VALID_GROUPS = Set.of("LAPTOP", "PC", "ACCESSORY");

    private static final String[] HEADERS = {
            "Slug (để trống tự sinh)",
            "Tên sản phẩm (*)",
            "Thương hiệu (*)",
            "Danh mục (*)",
            "Nhóm (LAPTOP|PC|ACCESSORY)",
            "Giá bán VNĐ (*)",
            "Bảo hành (tháng)",
            "Thông số kỹ thuật (Nhãn: Giá trị | ...)",
            "Danh sách ảnh (cách nhau dấu |)",
            "Mô tả chi tiết",
            "Số lượng tồn kho"
    };

    private static final int[] COL_WIDTHS = {
            30, 42, 16, 26, 22, 18, 16, 50, 45, 45, 18
    };

    private final ProductRepository productRepository;
    private final BrandsRepository brandsRepository;
    private final CategoriesRepository categoriesRepository;
    private final InventoryRepository inventoryRepository;
    private final ProductImageRepository productImageRepository;
    private final BranchService branchService;

    @Autowired
    public ProductExcelServiceImpl(
            ProductRepository productRepository,
            BrandsRepository brandsRepository,
            CategoriesRepository categoriesRepository,
            InventoryRepository inventoryRepository,
            ProductImageRepository productImageRepository,
            BranchService branchService
    ) {
        this.productRepository = productRepository;
        this.brandsRepository = brandsRepository;
        this.categoriesRepository = categoriesRepository;
        this.inventoryRepository = inventoryRepository;
        this.productImageRepository = productImageRepository;
        this.branchService = branchService;
    }

    public ProductExcelServiceImpl(
            ProductRepository productRepository,
            BrandsRepository brandsRepository,
            CategoriesRepository categoriesRepository,
            InventoryRepository inventoryRepository,
            ProductImageRepository productImageRepository
    ) {
        this(productRepository, brandsRepository, categoriesRepository, inventoryRepository, productImageRepository, null);
    }

    @Override
    public byte[] generateTemplateWorkbook() {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("SanPham");
            createStyledHeaderRow(wb, sheet);

            addSampleRow(sheet, 1,
                    "laptop-lenovo-thinkpad-e14-gen-5",
                    "Laptop Lenovo ThinkPad E14 Gen 5 i5-13420H 16GB 512GB",
                    "Lenovo",
                    "Laptop Văn phòng & Doanh nhân",
                    "LAPTOP",
                    17990000L,
                    24,
                    "CPU: Intel Core i5-13420H | RAM: 16GB DDR4 | Ổ cứng: 512GB SSD NVMe | Màn hình: 14 inch FHD+ IPS",
                    "https://images.unsplash.com/photo-1588872657578-7efd1f1555ed?w=700&q=80",
                    "Dòng ThinkPad bền bỉ đạt chuẩn quân đội, bàn phím gõ êm tối ưu cho kỹ sư và văn phòng.",
                    14
            );
            addSampleRow(sheet, 2,
                    "man-hinh-asus-proart-pa278qv-27-2k",
                    "Màn Hình Đồ Họa Asus ProArt PA278QV 27 inch 2K IPS 75Hz",
                    "Asus",
                    "Màn hình máy tính",
                    "PC",
                    6890000L,
                    36,
                    "Kích thước: 27 inch WQHD 2K | Tấm nền: IPS 100% sRGB | Tần số quét: 75Hz | Kết nối: DisplayPort, HDMI, USB Hub",
                    "https://images.unsplash.com/photo-1527443224154-c4a3942d3acf?w=700&q=80",
                    "Màn hình chuẩn màu chuyên dụng cho thiết kế đồ họa và chỉnh sửa ảnh/video.",
                    10
            );
            addSampleRow(sheet, 3,
                    "tai-nghe-gaming-logitech-g435-lightspeed",
                    "Tai Nghe Không Dây Logitech G435 Lightspeed Bluetooth",
                    "Logitech",
                    "Tai nghe & Phụ kiện",
                    "ACCESSORY",
                    1390000L,
                    12,
                    "Kết nối: Lightspeed USB & Bluetooth | Trọng lượng: 165g | Thời lượng pin: 18 giờ",
                    "https://images.unsplash.com/photo-1505740420928-5e560c06d30e?w=600&q=80",
                    "Tai nghe chụp tai không dây siêu nhẹ hỗ trợ cả PC, Mac và điện thoại.",
                    20
            );

            Sheet guide = wb.createSheet("HuongDan");
            guide.setColumnWidth(0, 95 * 256);
            String[] lines = {
                    "HƯỚNG DẪN NHẬP DỮ LIỆU SẢN PHẨM & TỒN KHO HÀNG LOẠT (HK COMPUTER)",
                    "1. Các cột có dấu (*) là bắt buộc: Tên sản phẩm, Thương hiệu, Danh mục, Giá bán VNĐ (> 0).",
                    "2. Cột Slug: Nếu để trống, hệ thống tự động sinh từ Tên sản phẩm. Nếu trùng Slug hoặc Tên sản phẩm đã có, hệ thống sẽ CẬP NHẬT (Upsert).",
                    "3. Thương hiệu & Danh mục: Nếu tên chưa tồn tại trong hệ thống, hệ thống sẽ tự động tạo mới.",
                    "4. Cột Danh sách ảnh: Có thể nhập 1 hoặc nhiều đường dẫn ảnh ngăn cách bởi dấu gạch đứng | (ảnh đầu tiên là ảnh đại diện).",
                    "5. Số lượng tồn kho: Nhập số nguyên >= 0 để cập nhật kho trung tâm HK COMPUTER."
            };
            for (int i = 0; i < lines.length; i++) {
                Row r = guide.createRow(i);
                r.createCell(0).setCellValue(lines[i]);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new BusinessException("Không thể khởi tạo file Excel mẫu: " + e.getMessage());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportCatalogWorkbook(String groupType) {
        String normGroup = (groupType != null && !groupType.isBlank() && !"ALL".equalsIgnoreCase(groupType.trim()))
                ? groupType.trim().toUpperCase(Locale.ROOT)
                : null;

        List<Products> allProducts = productRepository.findAllWithBrandAndCategory();
        List<Products> filtered = normGroup == null
                ? allProducts
                : allProducts.stream().filter(p -> {
                    String g = (p.getCategories() != null && p.getCategories().getGroupType() != null)
                            ? p.getCategories().getGroupType().toUpperCase(Locale.ROOT)
                            : "LAPTOP";
                    return normGroup.equals(g);
                }).toList();

        List<Long> pIds = filtered.stream().map(Products::getId).toList();
        List<Inventory> inventories = pIds.isEmpty() ? List.of() : inventoryRepository.findByProducts_IdIn(pIds);
        List<ProductImage> productImages = pIds.isEmpty() ? List.of() : productImageRepository.findByProduct_IdInOrderBySortOrderAscIdAsc(pIds);

        Map<Long, Integer> stockByProduct = new HashMap<>();
        for (Inventory inv : inventories) {
            if (inv.getProducts() != null && inv.getProducts().getId() != null) {
                stockByProduct.merge(inv.getProducts().getId(), Math.max(0, inv.getSoluong()), Integer::sum);
            }
        }

        Map<Long, List<String>> imagesByProduct = new HashMap<>();
        for (ProductImage pi : productImages) {
            if (pi.getProduct() != null && pi.getProduct().getId() != null && pi.getImageUrl() != null && !pi.getImageUrl().isBlank()) {
                imagesByProduct.computeIfAbsent(pi.getProduct().getId(), k -> new ArrayList<>()).add(pi.getImageUrl().trim());
            }
        }

        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("SanPham");
            createStyledHeaderRow(wb, sheet);

            int rowIdx = 1;
            for (Products p : filtered) {
                Row row = sheet.createRow(rowIdx++);
                String catName = p.getCategories() != null ? p.getCategories().getNameCategories() : "";
                String brandName = p.getBrands() != null ? p.getBrands().getNameBrands() : "";
                String gType = (p.getCategories() != null && p.getCategories().getGroupType() != null)
                        ? p.getCategories().getGroupType().toUpperCase(Locale.ROOT)
                        : "LAPTOP";
                List<String> imgs = imagesByProduct.getOrDefault(p.getId(), List.of());
                String joinedImgs = !imgs.isEmpty()
                        ? String.join(" | ", imgs)
                        : (p.getImage() != null ? p.getImage() : "");

                row.createCell(0).setCellValue(p.getSlug() != null ? p.getSlug() : "");
                row.createCell(1).setCellValue(p.getNameProduct() != null ? p.getNameProduct() : "");
                row.createCell(2).setCellValue(brandName != null ? brandName : "");
                row.createCell(3).setCellValue(catName != null ? catName : "");
                row.createCell(4).setCellValue(gType);
                row.createCell(5).setCellValue(p.getPrice() != null ? p.getPrice().doubleValue() : 0);
                row.createCell(6).setCellValue(p.getWarrantyMonths() != null ? p.getWarrantyMonths() : 24);
                row.createCell(7).setCellValue(p.getSpecs() != null ? p.getSpecs() : "");
                row.createCell(8).setCellValue(joinedImgs);
                row.createCell(9).setCellValue(p.getDescription() != null ? p.getDescription() : "");
                row.createCell(10).setCellValue(stockByProduct.getOrDefault(p.getId(), 0));
            }

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new BusinessException("Không thể xuất danh sách sản phẩm ra Excel: " + e.getMessage());
        }
    }

    @Override
    @Transactional
    public ProductExcelImportResult importCatalogWorkbook(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Vui lòng chọn file Excel (.xlsx) để tải lên.");
        }
        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase(Locale.ROOT) : "";
        if (!filename.endsWith(".xlsx")) {
            throw new BusinessException("Định dạng không hỗ trợ. Vui lòng sử dụng file Excel chuẩn (.xlsx).");
        }

        DataFormatter formatter = new DataFormatter();
        int totalRows = 0;
        int createdCount = 0;
        int updatedCount = 0;
        List<ExcelImportError> errors = new ArrayList<>();

        ZipSecureFile.setMinInflateRatio(0.01d);
        try (InputStream is = file.getInputStream(); Workbook wb = new XSSFWorkbook(is)) {
            if (wb.getNumberOfSheets() == 0) {
                throw new BusinessException("File Excel không chứa sheet dữ liệu nào.");
            }
            Sheet sheet = wb.getSheetAt(0);
            int lastRow = Math.min(sheet.getLastRowNum(), 2000);

            for (int r = 1; r <= lastRow; r++) {
                Row row = sheet.getRow(r);
                if (isRowBlank(row, formatter)) {
                    continue;
                }
                totalRows++;
                int displayRow = r + 1;

                String rawSlug = readString(row, 0, formatter);
                String nameProduct = readString(row, 1, formatter);
                String brandName = readString(row, 2, formatter);
                String categoryName = readString(row, 3, formatter);
                String rawGroup = readString(row, 4, formatter);
                String rawPrice = readString(row, 5, formatter);
                String rawWarranty = readString(row, 6, formatter);
                String specs = readString(row, 7, formatter);
                String rawImages = readString(row, 8, formatter);
                String description = readString(row, 9, formatter);

                try {
                    if (nameProduct.isBlank()) {
                        throw new BusinessException("Thiếu Tên sản phẩm (*)");
                    }
                    if (brandName.isBlank()) {
                        throw new BusinessException("Thiếu Thương hiệu (*)");
                    }
                    if (categoryName.isBlank()) {
                        throw new BusinessException("Thiếu Danh mục (*)");
                    }

                    BigDecimal price = parsePriceCell(row.getCell(5), rawPrice);
                    if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
                        throw new BusinessException("Giá bán VNĐ không hợp lệ (phải > 0)");
                    }

                    String groupType = resolveGroupType(rawGroup, categoryName);
                    Integer warrantyMonths = parseOptionalStock(row.getCell(6), rawWarranty, "Bảo hành (tháng)");
                    Integer stockQty = parseOptionalStock(row.getCell(10), readString(row, 10, formatter), "Số lượng tồn kho");

                    Brands brand = resolveOrCreateBrand(brandName);
                    Categories category = resolveOrCreateCategory(categoryName, groupType);

                    String normalizedSlug = !rawSlug.isBlank() ? slugify(rawSlug) : slugify(nameProduct);
                    Optional<Products> existingOpt = productRepository.findBySlug(normalizedSlug)
                            .or(() -> productRepository.findByNameProduct(nameProduct));

                    Products entity;
                    boolean isNew = existingOpt.isEmpty();
                    if (isNew) {
                        entity = new Products();
                        entity.setSlug(ensureUniqueSlug(normalizedSlug));
                    } else {
                        entity = existingOpt.get();
                        if (!rawSlug.isBlank() && !normalizedSlug.equalsIgnoreCase(entity.getSlug())) {
                            Optional<Products> conflict = productRepository.findBySlug(normalizedSlug);
                            if (conflict.isEmpty() || conflict.get().getId().equals(entity.getId())) {
                                entity.setSlug(normalizedSlug);
                            }
                        }
                    }

                    List<String> parsedImages = parsePipeImages(rawImages);
                    entity.setNameProduct(nameProduct);
                    entity.setBrands(brand);
                    entity.setCategories(category);
                    entity.setPrice(price);
                    entity.setWarrantyMonths(warrantyMonths != null && warrantyMonths > 0
                            ? warrantyMonths
                            : ("PC".equals(groupType) ? 36 : ("ACCESSORY".equals(groupType) ? 12 : 24)));
                    if (!specs.isBlank() || isNew) entity.setSpecs(specs);
                    if (!parsedImages.isEmpty()) {
                        entity.setImage(parsedImages.get(0));
                    } else if (isNew) {
                        entity.setImage("");
                    }
                    if (!description.isBlank() || isNew) entity.setDescription(description);

                    Products saved = productRepository.save(entity);
                    if (!parsedImages.isEmpty()) {
                        productImageRepository.deleteByProductId(saved.getId());
                        for (int idx = 0; idx < parsedImages.size(); idx++) {
                            productImageRepository.save(ProductImage.builder()
                                    .product(saved)
                                    .imageUrl(parsedImages.get(idx))
                                    .sortOrder(idx)
                                    .build());
                        }
                    }
                    upsertWarehouseStock(saved, stockQty, isNew);

                    if (isNew) createdCount++;
                    else updatedCount++;
                } catch (Exception rowEx) {
                    errors.add(new ExcelImportError(
                            displayRow,
                            nameProduct.isBlank() ? "(Chưa có tên)" : nameProduct,
                            rowEx.getMessage() != null ? rowEx.getMessage() : "Dữ liệu dòng không hợp lệ"
                    ));
                }
            }
        } catch (BusinessException be) {
            throw be;
        } catch (Exception e) {
            throw new BusinessException("Không thể đọc file Excel (.xlsx): " + e.getMessage());
        }

        return new ProductExcelImportResult(totalRows, createdCount, updatedCount, errors.size(), errors);
    }

    private List<String> parsePipeImages(String rawImages) {
        if (rawImages == null || rawImages.isBlank()) return List.of();
        List<String> list = new ArrayList<>();
        for (String part : rawImages.split("\\|")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty() && !list.contains(trimmed)) {
                list.add(trimmed);
            }
        }
        return list;
    }

    private void upsertWarehouseStock(Products product, Integer stockVal, boolean isNewProduct) {
        if (stockVal == null && !isNewProduct) return;
        int safeQty = stockVal != null ? Math.max(0, stockVal) : 0;

        Branch primaryBranch = branchService != null ? branchService.getPrimaryBranch() : null;
        Optional<Inventory> existing = (primaryBranch != null && primaryBranch.getId() != null)
                ? inventoryRepository.findByProducts_IdAndBranch_Id(product.getId(), primaryBranch.getId())
                : inventoryRepository.findByProducts_Id(product.getId());

        Inventory inv = existing.orElseGet(() -> {
            Inventory created = new Inventory();
            created.setProducts(product);
            created.setBranch(primaryBranch);
            created.setSelled(0);
            return created;
        });
        inv.setSoluong(safeQty);
        inventoryRepository.save(inv);
    }

    private Brands resolveOrCreateBrand(String brandName) {
        String clean = brandName.trim();
        return brandsRepository.findByNameBrandsIgnoreCase(clean)
                .orElseGet(() -> {
                    Brands b = new Brands();
                    b.setNameBrands(clean);
                    b.setSlug(slugify(clean));
                    b.setLogo("");
                    return brandsRepository.save(b);
                });
    }

    private Categories resolveOrCreateCategory(String categoryName, String groupType) {
        String clean = categoryName.trim();
        String slug = slugify(clean);
        return categoriesRepository.findByNameCategoriesIgnoreCase(clean)
                .or(() -> categoriesRepository.findBySlugIgnoreCase(slug))
                .map(existing -> {
                    if (existing.getGroupType() == null || existing.getGroupType().isBlank()) {
                        existing.setGroupType(groupType);
                        return categoriesRepository.save(existing);
                    }
                    return existing;
                })
                .orElseGet(() -> {
                    Categories c = new Categories();
                    c.setNameCategories(clean);
                    c.setSlug(slug);
                    c.setGroupType(groupType);
                    return categoriesRepository.save(c);
                });
    }

    private String resolveGroupType(String rawGroup, String categoryName) {
        if (rawGroup != null && !rawGroup.isBlank()) {
            String upper = rawGroup.trim().toUpperCase(Locale.ROOT);
            if (!VALID_GROUPS.contains(upper)) {
                throw new BusinessException("Nhóm ngành hàng không hợp lệ '" + rawGroup + "' (chỉ nhận LAPTOP, PC hoặc ACCESSORY)");
            }
            return upper;
        }
        String lowerCat = categoryName.toLowerCase(Locale.ROOT);
        if (lowerCat.matches(".*(phụ kiện|chuột|bàn phím|tai nghe|balo|túi|sạc|cáp|hub|ram|ssd|ổ cứng|linh kiện).*")) {
            return "ACCESSORY";
        }
        if (lowerCat.matches(".*(pc|máy bàn|workstation|màn hình|monitor|desktop).*")) {
            return "PC";
        }
        return "LAPTOP";
    }

    private BigDecimal parsePriceCell(Cell cell, String formatted) {
        if (cell != null && cell.getCellType() == CellType.NUMERIC) {
            return BigDecimal.valueOf(Math.round(cell.getNumericCellValue()));
        }
        if (formatted == null || formatted.isBlank()) {
            return null;
        }
        String digits = formatted.replaceAll("[^0-9\\-]", "");
        if (digits.isBlank() || "-".equals(digits)) {
            return null;
        }
        return new BigDecimal(digits);
    }

    private Integer parseOptionalStock(Cell cell, String formatted, String colLabel) {
        if (cell != null && cell.getCellType() == CellType.NUMERIC) {
            int val = (int) Math.round(cell.getNumericCellValue());
            if (val < 0) throw new BusinessException(colLabel + " không được âm");
            return val;
        }
        if (formatted == null || formatted.isBlank()) {
            return null;
        }
        try {
            int val = Integer.parseInt(formatted.replaceAll("[^0-9\\-]", ""));
            if (val < 0) throw new BusinessException(colLabel + " không được âm");
            return val;
        } catch (NumberFormatException e) {
            throw new BusinessException(colLabel + " phải là số nguyên hợp lệ");
        }
    }

    private void createStyledHeaderRow(Workbook wb, Sheet sheet) {
        CellStyle headerStyle = wb.createCellStyle();
        headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        Font font = wb.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        headerStyle.setFont(font);

        Row header = sheet.createRow(0);
        for (int i = 0; i < HEADERS.length; i++) {
            Cell cell = header.createCell(i);
            cell.setCellValue(HEADERS[i]);
            cell.setCellStyle(headerStyle);
            sheet.setColumnWidth(i, COL_WIDTHS[i] * 256);
        }
    }

    private void addSampleRow(
            Sheet sheet, int rowIdx, String slug, String name, String brand, String category,
            String group, long price, int warrantyMonths, String specs, String img, String desc, int stock
    ) {
        Row r = sheet.createRow(rowIdx);
        r.createCell(0).setCellValue(slug);
        r.createCell(1).setCellValue(name);
        r.createCell(2).setCellValue(brand);
        r.createCell(3).setCellValue(category);
        r.createCell(4).setCellValue(group);
        r.createCell(5).setCellValue(price);
        r.createCell(6).setCellValue(warrantyMonths);
        r.createCell(7).setCellValue(specs);
        r.createCell(8).setCellValue(img);
        r.createCell(9).setCellValue(desc);
        r.createCell(10).setCellValue(stock);
    }

    private static String readString(Row row, int colIdx, DataFormatter formatter) {
        if (row == null) return "";
        Cell cell = row.getCell(colIdx);
        if (cell == null) return "";
        return formatter.formatCellValue(cell).trim();
    }

    private static boolean isRowBlank(Row row, DataFormatter formatter) {
        if (row == null) return true;
        for (int i = 0; i < HEADERS.length; i++) {
            if (!readString(row, i, formatter).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private String ensureUniqueSlug(String baseSlug) {
        String base = baseSlug.isBlank() ? "san-pham" : baseSlug;
        String candidate = base;
        int suffix = 1;
        while (productRepository.findBySlug(candidate).isPresent()) {
            candidate = base + "-" + (suffix++);
        }
        return candidate;
    }

    private static String slugify(String input) {
        if (input == null || input.isBlank()) return "san-pham";
        String replaced = input.replace('đ', 'd').replace('Đ', 'D');
        String slug = Normalizer.normalize(replaced, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        return slug.isBlank() ? "san-pham" : slug;
    }
}
