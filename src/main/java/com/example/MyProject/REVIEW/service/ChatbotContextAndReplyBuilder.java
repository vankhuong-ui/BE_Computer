package com.example.MyProject.REVIEW.service;

import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.REVIEW.service.ChatbotCatalogMatcher.PriceRange;
import com.example.MyProject.REVIEW.service.ChatbotCatalogMatcher.ProductWithStock;
import com.example.MyProject.common.StoreConstants;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Builds compact store database context for Groq prompts and deterministic local fallback replies.
 * Extracted from ChatbotServiceImpl to keep orchestration, intent parsing, and formatting modular.
 */
public final class ChatbotContextAndReplyBuilder {

    private ChatbotContextAndReplyBuilder() {
    }

    public record ChatIntent(
            String normalizedQuery,
            PriceRange priceRange,
            List<String> searchTokens,
            boolean isPerformanceQuery,
            boolean isCapability,
            boolean isMostExpensive,
            boolean isCheapest,
            boolean isBuyOrCheckout,
            boolean isWarranty,
            boolean isRepair,
            boolean isPayment,
            boolean isStoreInfo,
            boolean isGreeting,
            boolean isThanks,
            boolean isProductList,
            boolean isInventory,
            boolean hasProductQuery
    ) {
    }

    public static String buildDatabaseContext(
            ProductWithStock focusedProduct,
            List<ProductWithStock> products,
            List<ProductWithStock> catalogProducts,
            ChatIntent intent) {

        StringBuilder ctx = new StringBuilder();
        ctx.append("ĐỊA CHỈ CỬA HÀNG DUY NHẤT: ").append(StoreConstants.STORE_FULL_LABEL)
                .append(" (Hotline: ").append(StoreConstants.STORE_HOTLINE)
                .append(", giờ hoạt động: ").append(StoreConstants.STORE_HOURS)
                .append(", giao hàng toàn quốc).\n");
        int baseContextLength = ctx.length();

        if (focusedProduct != null) {
            ctx.append("\nSẢN PHẨM KHÁCH ĐANG XEM / QUAN TÂM:\n");
            appendProductLines(ctx, List.of(focusedProduct), intent.normalizedQuery(), intent.isPerformanceQuery());
        }

        if (intent.isCapability()) {
            ctx.append("""
                    KHẢ NĂNG HỖ TRỢ CỦA TRỢ LÝ HK COMPUTER:
                    - Tìm kiếm và tư vấn sản phẩm theo tên, hãng, danh mục, ngân sách hoặc nhu cầu chơi game / đồ họa.
                    - Kiểm tra tình trạng còn hàng hay tạm hết hàng tại cửa hàng.
                    - Liệt kê sản phẩm giá cao nhất / thấp nhất tại cửa hàng.
                    - Hướng dẫn tra cứu và gửi yêu cầu bảo hành điện tử: [Tra cứu bảo hành](warranty.html)
                    - Hướng dẫn đặt lịch sửa chữa trong ngày tại cửa hàng hoặc tận nơi: [Đặt lịch sửa chữa](index.html#repair-center)
                    - Hướng dẫn thanh toán chuyển khoản ngân hàng (Quét mã VietQR), VNPay, COD và gửi link trang mua/thanh toán: [Đi tới trang thanh toán](checkout.html)
                    """);
        }

        List<ProductWithStock> otherProducts = focusedProduct == null
                ? products
                : products.stream()
                        .filter(p -> p.product().getId() == null || !p.product().getId().equals(focusedProduct.product().getId()))
                        .toList();

        if (!otherProducts.isEmpty()) {
            if (intent.isMostExpensive()) {
                ctx.append("SẢN PHẨM XẾP HẠNG GIÁ CAO NHẤT TẠI HK COMPUTER (từ cao xuống thấp):\n");
            } else if (intent.isCheapest()) {
                ctx.append("SẢN PHẨM XẾP HẠNG GIÁ THẤP NHẤT TẠI HK COMPUTER (từ thấp lên cao):\n");
            } else {
                ctx.append("SẢN PHẨM PHÙ HỢP TẠI HK COMPUTER:\n");
            }
            appendProductLines(ctx, otherProducts, intent.normalizedQuery(), intent.isPerformanceQuery());
        } else if (intent.hasProductQuery() && focusedProduct == null) {
            ctx.append("Không tìm thấy sản phẩm khớp trực tiếp với yêu cầu");
            if (intent.priceRange() != null) {
                ctx.append(" (").append(intent.priceRange().describe()).append(")");
            }
            ctx.append(" trong hệ thống HK COMPUTER.\n");
            if (!catalogProducts.isEmpty()) {
                ctx.append("\nDANH SÁCH SẢN PHẨM HIỆN CÓ TẠI CỬA HÀNG:\n");
                appendProductLines(ctx, catalogProducts, intent.normalizedQuery(), intent.isPerformanceQuery());
            }
        } else if (!catalogProducts.isEmpty()) {
            ctx.append("DANH SÁCH SẢN PHẨM HIỆN CÓ TẠI CỬA HÀNG:\n");
            appendProductLines(ctx, catalogProducts, intent.normalizedQuery(), intent.isPerformanceQuery());
        }

        if (intent.isBuyOrCheckout()) {
            ctx.append("\nHƯỚNG DẪN MUA HÀNG & THANH TOÁN:\n")
                    .append("- Trợ lý KHÔNG thể tự động đặt đơn, thêm vào giỏ hoặc mở trình duyệt thanh toán thay khách.\n")
                    .append("- Hãy hướng dẫn khách bấm vào link sản phẩm (nếu có) để chọn Thêm vào giỏ / Mua ngay, sau đó vào [Đi tới trang thanh toán](checkout.html) và chọn Chuyển khoản ngân hàng (Quét mã VietQR).\n");
        }

        if (intent.isWarranty()) {
            ctx.append("\nCHÍNH SÁCH BẢO HÀNH ĐIỆN TỬ:\n")
                    .append("- Thẻ bảo hành được tính từ thời điểm thanh toán (12 - 36 tháng tùy sản phẩm).\n")
                    .append("- Mỗi thiết bị có mã Serial dạng BH-MãĐơn-MãSP-SốThiếtBị.\n")
                    .append("- Khách cần đăng nhập và chỉ tra cứu được đơn hàng của mình: [Tra cứu bảo hành](warranty.html)\n");
        }

        if (intent.isRepair()) {
            ctx.append("\nDỊCH VỤ ĐẶT LỊCH SỬA CHỮA TRONG NGÀY:\n")
                    .append("- HK COMPUTER hỗ trợ đặt lịch sửa chữa trực tuyến với 2 hình thức: Sửa tại cửa hàng (123 Thái Hà, Hà Nội) hoặc Kỹ thuật viên hỗ trợ tận nơi — Giảm 20.000đ khi đặt lịch trước.\n")
                    .append("- Đường dẫn đặt lịch: [Đặt lịch sửa chữa](index.html#repair-center)\n");
        }

        if (intent.isPayment()) {
            ctx.append("\nPHƯƠNG THỨC THANH TOÁN:\n")
                    .append("- HK COMPUTER hỗ trợ Chuyển khoản ngân hàng (Quét mã VietQR tự động xác nhận giao dịch), VNPay và thanh toán khi nhận hàng (COD).\n")
                    .append("- Đường dẫn thanh toán: [Đi tới trang thanh toán](checkout.html)\n");
        }

        if (intent.isStoreInfo()) {
            ctx.append("\nTHÔNG TIN SHOWROOM:\n")
                    .append("- Địa chỉ: ").append(StoreConstants.STORE_ADDRESS).append('\n')
                    .append("- Hotline: ").append(StoreConstants.STORE_HOTLINE).append('\n')
                    .append("- Giờ hoạt động: ").append(StoreConstants.STORE_HOURS).append('\n')
                    .append("- Xem vị trí và đặt lịch: [Thông tin showroom](index.html#repair-center)\n");
        }

        if (ctx.length() == baseContextLength) {
            if (intent.isGreeting()) {
                ctx.append("Khách hàng đang chào hỏi. Hãy chào lại thân thiện và giới thiệu bạn hỗ trợ tìm sản phẩm, xem giá, kiểm tra còn hàng, bảo hành, sửa chữa và thanh toán.");
            } else if (intent.isThanks()) {
                ctx.append("Khách hàng đang cảm ơn. Hãy đáp lại lịch sự, thân thiện.");
            } else {
                ctx.append("Không có dữ liệu sản phẩm khớp. Nếu đây là câu hỏi ngoài phạm vi sản phẩm, bảo hành, sửa chữa hoặc thanh toán của HK COMPUTER, hãy từ chối lịch sự.");
            }
        }

        return ctx.toString();
    }

    public static String buildLocalReply(
            ProductWithStock focusedProduct,
            List<ProductWithStock> products,
            ChatIntent intent) {

        StringBuilder reply = new StringBuilder();

        if (intent.isCapability() && !intent.hasProductQuery() && focusedProduct == null
                && !intent.isWarranty() && !intent.isRepair() && !intent.isPayment() && !intent.isBuyOrCheckout()) {
            return """
                    Mình hỗ trợ nhanh tại **HK COMPUTER** (123 Thái Hà, Hà Nội):
                    • Tư vấn cấu hình, ước tính FPS game & tìm máy theo ngân sách
                    • Kiểm tra tình trạng còn hàng tại showroom
                    • Bảo hành điện tử (mã BH-MãĐơn-MãSP-SốThiếtBị) [Tra cứu bảo hành](warranty.html)
                    • Đặt lịch sửa chữa tại cửa hàng hoặc tận nơi [Đặt lịch sửa chữa](index.html#repair-center)
                    • Thanh toán VietQR, VNPay, COD [Đi tới trang thanh toán](checkout.html)""";
        }

        if (intent.isBuyOrCheckout()) {
            reply.append("Bạn bấm link bên dưới để mua hàng và chọn **Chuyển khoản ngân hàng (Quét mã VietQR)**, VNPay hoặc COD:\n");
        }

        boolean isPolicyIntent = intent.isWarranty() || intent.isRepair() || intent.isPayment() || intent.isBuyOrCheckout();

        boolean answeredFocusedOnly = focusedProduct != null
                && !intent.isProductList()
                && !intent.isMostExpensive()
                && !intent.isCheapest()
                && intent.priceRange() == null
                && (products.isEmpty() || (products.size() == 1 && Objects.equals(products.get(0).product().getId(), focusedProduct.product().getId())));

        if (answeredFocusedOnly) {
            Products p = focusedProduct.product();
            reply.append("**").append(nullSafe(p.getNameProduct())).append("** — **")
                    .append(formatPrice(p.getPrice())).append("** (")
                    .append(stockLabel(focusedProduct.inStock())).append(")");
            if (p.getSpecs() != null && !p.getSpecs().isBlank()) {
                reply.append("\n• Cấu hình: ").append(truncate(p.getSpecs().trim(), 140));
            }
            if (intent.isPerformanceQuery()) {
                String perfHint = ChatbotPerformanceAdvisor.estimateSummary(p, intent.normalizedQuery());
                if (!perfHint.isBlank()) {
                    reply.append("\n• Hiệu năng: ").append(perfHint);
                }
            }
            if (p.getWarrantyMonths() != null && p.getWarrantyMonths() > 0) {
                reply.append("\n• Bảo hành: ").append(p.getWarrantyMonths()).append(" tháng");
            }
            if (p.getId() != null) {
                reply.append("\n[Xem & mua ").append(nullSafe(p.getNameProduct()))
                        .append("](detailproductuser.html?id=").append(p.getId()).append(")");
            }
        } else if (intent.hasProductQuery()) {
            if (products.isEmpty()) {
                if (!isPolicyIntent || intent.isProductList() || intent.isInventory() || intent.priceRange() != null) {
                    appendParagraph(reply, buildNotFoundMessage(intent.priceRange(), intent.searchTokens()));
                }
            } else {
                if (intent.isMostExpensive()) {
                    appendExtremumReply(reply, "Sản phẩm giá cao nhất tại HK COMPUTER: **", products, intent);
                } else if (intent.isCheapest()) {
                    appendExtremumReply(reply, "Sản phẩm giá thấp nhất tại HK COMPUTER: **", products, intent);
                } else {
                    if (!intent.isBuyOrCheckout()) {
                        if (intent.isProductList()) {
                            reply.append("Các sản phẩm hiện có tại HK COMPUTER:\n");
                        } else if (intent.isPerformanceQuery()) {
                            reply.append("Gợi ý cấu hình & mức FPS tham khảo:\n");
                        } else if (intent.isInventory()) {
                            reply.append("Tình trạng hàng tại HK COMPUTER:\n");
                        } else {
                            reply.append("Sản phẩm phù hợp tại HK COMPUTER:\n");
                        }
                    }
                    appendProductBullets(reply, products, !intent.isProductList(), intent.normalizedQuery(), intent.isPerformanceQuery());
                }
            }
        }

        if (intent.isWarranty()) {
            appendParagraph(reply,
                    "Bảo hành điện tử 12–36 tháng tính từ lúc thanh toán (mã BH-MãĐơn-MãSP-SốThiếtBị). Bạn đăng nhập để tra cứu đơn hàng của mình. [Tra cứu bảo hành](warranty.html)");
        }

        if (intent.isRepair()) {
            appendParagraph(reply,
                    "Đặt lịch sửa chữa trong ngày tại 123 Thái Hà hoặc kỹ thuật viên hỗ trợ tận nơi (giảm 20.000đ khi đặt trước). [Đặt lịch sửa chữa](index.html#repair-center)");
        }

        if (intent.isPayment() || intent.isBuyOrCheckout()) {
            appendParagraph(reply,
                    "Hỗ trợ thanh toán **Chuyển khoản ngân hàng (Quét mã VietQR)** tự động xác nhận, VNPay và COD. [Đi tới trang thanh toán](checkout.html)");
        }

        if (intent.isStoreInfo()) {
            appendParagraph(reply,
                    "Showroom HK COMPUTER: " + StoreConstants.STORE_ADDRESS
                            + " | Hotline: " + StoreConstants.STORE_HOTLINE
                            + " | Giờ mở cửa: " + StoreConstants.STORE_HOURS
                            + ". [Thông tin showroom](index.html#repair-center)");
        }

        if (reply.isEmpty()) {
            if (intent.isGreeting()) {
                return "Chào bạn! Cần tư vấn cấu hình, ước tính FPS game, kiểm tra còn hàng hay bảo hành tại HK COMPUTER cứ nhắn mình nhé.";
            }
            if (intent.isThanks()) {
                return "Không có gì ạ! Cần tư vấn thêm về sản phẩm hay dịch vụ tại HK COMPUTER cứ nhắn mình nhé.";
            }
            return "Mình hỗ trợ tư vấn sản phẩm, hiệu năng chơi game/đồ họa, tình trạng còn hàng, bảo hành, sửa chữa và thanh toán tại HK COMPUTER. Bạn cần hỏi mục nào ạ?";
        }

        return reply.toString().trim();
    }

    private static void appendExtremumReply(
            StringBuilder reply,
            String heading,
            List<ProductWithStock> products,
            ChatIntent intent) {
        ProductWithStock top = products.get(0);
        reply.append(heading)
                .append(nullSafe(top.product().getNameProduct()))
                .append("** — ").append(formatPrice(top.product().getPrice()))
                .append(" — ").append(stockLabel(top.inStock()));
        if (top.product().getId() != null) {
            reply.append(" [Xem & mua ").append(nullSafe(top.product().getNameProduct()))
                    .append("](detailproductuser.html?id=").append(top.product().getId()).append(")");
        }
        if (products.size() > 1) {
            reply.append("\nCác mẫu tiếp theo:\n");
            appendProductBullets(reply, products.subList(1, products.size()), true, intent.normalizedQuery(), intent.isPerformanceQuery());
        }
    }

    private static void appendProductLines(
            StringBuilder ctx,
            List<ProductWithStock> products,
            String normalizedQuery,
            boolean isPerformanceQuery) {
        for (ProductWithStock item : products) {
            Products p = item.product();
            ctx.append("- Tên: ").append(nullSafe(p.getNameProduct()))
                    .append(" | Giá: ").append(formatPrice(p.getPrice()))
                    .append(" | Tình trạng: ").append(stockLabel(item.inStock()));
            if (p.getWarrantyMonths() != null && p.getWarrantyMonths() > 0) {
                ctx.append(" | Bảo hành: ").append(p.getWarrantyMonths()).append(" tháng");
            }
            if (p.getBrands() != null && p.getBrands().getNameBrands() != null) {
                ctx.append(" | Hãng: ").append(p.getBrands().getNameBrands());
            }
            if (p.getCategories() != null && p.getCategories().getNameCategories() != null) {
                ctx.append(" | Danh mục: ").append(p.getCategories().getNameCategories());
            }
            if (p.getSpecs() != null && !p.getSpecs().isBlank()) {
                ctx.append(" | Thông số: ").append(p.getSpecs().trim());
            }
            String hwProfile = ChatbotPerformanceAdvisor.buildHardwareProfile(p);
            if (!hwProfile.isBlank() && (isPerformanceQuery || products.size() == 1)) {
                ctx.append(" | Hồ sơ phần cứng: ").append(hwProfile);
            }
            if (isPerformanceQuery) {
                String perfHint = ChatbotPerformanceAdvisor.estimateSummary(p, normalizedQuery);
                if (!perfHint.isBlank()) {
                    ctx.append(" | Đánh giá đáp ứng nhu cầu: ").append(perfHint);
                }
            }
            if (products.size() == 1 && p.getDescription() != null && !p.getDescription().isBlank()) {
                ctx.append(" | Mô tả: ").append(truncate(p.getDescription().trim(), 120));
            }
            if (p.getId() != null) {
                ctx.append(" | Link: [Xem & mua ").append(nullSafe(p.getNameProduct()))
                        .append("](detailproductuser.html?id=").append(p.getId()).append(")");
            }
            ctx.append("\n");
        }
    }

    private static String buildNotFoundMessage(PriceRange priceRange, List<String> searchTokens) {
        StringBuilder sb = new StringBuilder("Hiện tại HK COMPUTER chưa tìm thấy sản phẩm phù hợp");
        if (priceRange != null) {
            sb.append(" trong tầm giá ").append(priceRange.describe());
        } else if (!searchTokens.isEmpty()) {
            sb.append(" với từ khóa \"").append(String.join(" ", searchTokens)).append("\"");
        }
        sb.append(". Bạn có thể thử tên sản phẩm, tên hãng (Asus, Dell, Lenovo, Logitech...) hoặc khoảng giá khác để mình kiểm tra giúp nhé!");
        return sb.toString();
    }

    private static void appendProductBullets(
            StringBuilder reply,
            List<ProductWithStock> products,
            boolean includeSpecs,
            String normalizedQuery,
            boolean isPerformanceQuery) {
        for (ProductWithStock item : products) {
            Products p = item.product();
            reply.append("• **").append(nullSafe(p.getNameProduct())).append("**")
                    .append(" — ").append(formatPrice(p.getPrice()))
                    .append(" — ").append(stockLabel(item.inStock()));
            if (includeSpecs && p.getSpecs() != null && !p.getSpecs().isBlank()) {
                reply.append(" | ").append(truncate(p.getSpecs().trim(), 90));
            }
            if (isPerformanceQuery) {
                String perfHint = ChatbotPerformanceAdvisor.estimateSummary(p, normalizedQuery);
                if (!perfHint.isBlank()) {
                    reply.append("\n  ↳ ").append(perfHint);
                }
            }
            if (p.getId() != null) {
                reply.append(" [Xem & mua ").append(nullSafe(p.getNameProduct()))
                        .append("](detailproductuser.html?id=").append(p.getId()).append(")");
            }
            reply.append("\n");
        }
    }

    private static String stockLabel(boolean inStock) {
        return inStock ? "Còn hàng" : "Tạm hết hàng";
    }

    private static void appendParagraph(StringBuilder sb, String text) {
        if (!sb.isEmpty()) {
            sb.append("\n\n");
        }
        sb.append(text);
    }

    private static String formatPrice(BigDecimal price) {
        if (price == null) {
            return "Liên hệ";
        }
        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.of("vi", "VN"));
        return nf.format(price.longValue()) + "₫";
    }

    private static String truncate(String text, int maxLen) {
        if (text == null || text.length() <= maxLen) {
            return text == null ? "" : text;
        }
        return text.substring(0, maxLen) + "...";
    }

    private static String nullSafe(String s) {
        return s == null ? "" : s;
    }
}
