package com.example.MyProject.REVIEW.service;

import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.REVIEW.service.ChatbotCatalogMatcher.ProductWithStock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Rule-based hardware performance & 1080p FPS estimator grounded strictly in a product's actual
 * CPU/GPU/RAM specs stored in the catalog. Never fabricates hardware specs not present on the item.
 */
public final class ChatbotPerformanceAdvisor {

    private static final Set<String> PERFORMANCE_NOISE_TOKENS = Set.of(
            "fps", "frame", "hz", "game", "gaming", "choi", "chien", "cay", "muot", "on", "tot",
            "lag", "giat", "nong", "mat", "setting", "max", "low", "medium", "high", "ultra", "fullhd", "1080p",
            "valorant", "valo", "lol", "lmht", "lien", "minh", "huyen", "thoai",
            "cs2", "csgo", "counter", "strike", "pubg", "gta", "gtav", "gta5",
            "fifa", "fc", "fconline", "fo4", "dota", "dota2", "genshin", "impact", "honkai",
            "naraka", "apex", "overwatch", "minecraft", "roblox",
            "wukong", "black", "myth", "cyberpunk", "elden", "ring", "aaa",
            "do", "hoa", "thiet", "ke", "render", "dung", "phim", "video", "edit",
            "premiere", "photoshop", "pts", "illustrator", "ai", "capcut", "lightroom",
            "autocad", "cad", "revit", "sketchup", "blender", "solidworks", "3d", "2d",
            "code", "coding", "lap", "trinh", "it", "van", "phong", "hoc", "tap", "sinh", "vien"
    );

    private static final Pattern HIGH_GPU_PATTERN = Pattern.compile(
            "\\b(rtx\\s*(3060|3070|3080|4060|4070|4080|4090)|rx\\s*(6600|6700|7600|7700))\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern MID_RTX4050_PATTERN = Pattern.compile(
            "\\b(rtx\\s*4050|rtx\\s*3050\\s*ti)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern ENTRY_DGPU_PATTERN = Pattern.compile(
            "\\b(rtx\\s*(2050|3050)|gtx\\s*(1650|1660)|rx\\s*(6500|5500)|mx\\s*(450|550))\\b",
            Pattern.CASE_INSENSITIVE
    );

    private ChatbotPerformanceAdvisor() {
    }

    public static boolean isPerformanceOrGamingQuery(String normalizedAlnum) {
        if (normalizedAlnum == null || normalizedAlnum.isBlank()) {
            return false;
        }
        String padded = " " + normalizedAlnum + " ";
        for (String phrase : List.of(
                "fps", "bao nhieu fps", "choi game", "chien game", "choi duoc", "chien duoc",
                "muot khong", "co muot", "co lag", "bi lag", "giat lag", "max setting",
                "valorant", "lien minh", "lol", "lmht", "cs2", "csgo", "pubg", "gta",
                "fc online", "fifa", "fo4", "dota", "genshin", "naraka", "apex",
                "minecraft", "roblox", "wukong", "cyberpunk", "elden ring", "game aaa",
                "lam do hoa", "dung phim", "render", "premiere", "photoshop", "autocad",
                "sketchup", "blender", "capcut", "hoc lap trinh", "viet code")) {
            if (padded.contains(" " + phrase + " ")) {
                return true;
            }
        }
        return false;
    }

    public static List<String> stripPerformanceTokens(List<String> searchTokens) {
        if (searchTokens == null || searchTokens.isEmpty()) {
            return List.of();
        }
        List<String> filtered = new ArrayList<>();
        for (String token : searchTokens) {
            if (token != null && !PERFORMANCE_NOISE_TOKENS.contains(token.toLowerCase(Locale.ROOT))) {
                filtered.add(token);
            }
        }
        return filtered;
    }

    public static boolean requiresDedicatedGpu(String normalizedAlnum) {
        if (normalizedAlnum == null) return false;
        String padded = " " + normalizedAlnum + " ";
        for (String heavy : List.of(
                "pubg", "gta", "gtav", "cs2", "wukong", "cyberpunk", "elden ring", "aaa",
                "naraka", "apex", "144 fps", "144fps", "200 fps", "200fps", "max setting",
                "render", "premiere", "blender", "3d", "chien game nang")) {
            if (padded.contains(" " + heavy + " ")) {
                return true;
            }
        }
        return false;
    }

    public static List<ProductWithStock> recommendForWorkload(
            List<ProductWithStock> allCatalog,
            String normalizedAlnum,
            int limit) {
        if (allCatalog == null || allCatalog.isEmpty()) {
            return List.of();
        }
        boolean preferDgpu = requiresDedicatedGpu(normalizedAlnum);
        return allCatalog.stream()
                .filter(item -> !isAccessoryOrMonitor(item.product()))
                .sorted(Comparator
                        .comparingInt((ProductWithStock item) -> scoreHardwareForWorkload(item, preferDgpu))
                        .reversed())
                .limit(Math.max(1, limit))
                .toList();
    }

    public static String estimateSummary(Products product, String normalizedAlnum) {
        if (product == null) {
            return "";
        }
        String rawText = ((product.getNameProduct() != null ? product.getNameProduct() : "") + " "
                + (product.getSpecs() != null ? product.getSpecs() : "") + " "
                + (product.getCategories() != null && product.getCategories().getNameCategories() != null
                        ? product.getCategories().getNameCategories() : ""))
                .toLowerCase(Locale.ROOT);

        if (isMonitor(rawText)) {
            return "Đây là màn hình hiển thị (không tự quyết định mức FPS; FPS phụ thuộc vào cấu hình PC/Laptop kết nối, còn tần số quét màn hình giúp hiển thị mượt theo số Hz tương ứng).";
        }
        if (isAccessory(rawText, product)) {
            return "Đây là phụ kiện ngoại vi hỗ trợ thao tác/trải nghiệm sử dụng, không quyết định mức FPS khi chơi game (FPS phụ thuộc vào CPU/GPU của Laptop hoặc PC).";
        }

        HardwareTier tier = detectTier(rawText);
        boolean has16GbPlus = rawText.contains("16gb") || rawText.contains("32gb") || rawText.contains("64gb");
        String targetGame = detectSpecificGameLabel(normalizedAlnum);

        return switch (tier) {
            case HIGH_DGPU -> buildHighGpuEstimate(targetGame, normalizedAlnum);
            case MID_RTX4050 -> buildMidGpuEstimate(targetGame, normalizedAlnum);
            case ENTRY_DGPU -> buildEntryGpuEstimate(targetGame, normalizedAlnum);
            case IGPU -> buildIgpuEstimate(targetGame, normalizedAlnum, has16GbPlus);
        };
    }

    private static String buildHighGpuEstimate(String targetGame, String q) {
        if (targetGame != null) {
            return switch (targetGame) {
                case "Valorant", "Liên Minh Huyền Thoại (LOL)", "FC Online" ->
                        "Ước tính chơi **" + targetGame + "** đạt khoảng **200–300+ FPS** (1080p High, rất mượt cho màn 144Hz–240Hz; tham khảo tùy thiết lập).";
                case "CS2" ->
                        "Ước tính chơi **CS2** đạt khoảng **160–230 FPS** (1080p Medium–High; tham khảo tùy thiết lập).";
                case "PUBG", "GTA V", "Apex Legends", "Genshin Impact" ->
                        "Ước tính chơi **" + targetGame + "** đạt khoảng **100–140 FPS** (1080p High; Genshin khóa trần 60 FPS mặc định rất mượt).";
                default ->
                        "Ước tính chơi **" + targetGame + "** đạt khoảng **65–100 FPS** (1080p High bật DLSS/FSR; tham khảo tùy thiết lập).";
            };
        }
        if (isCreativeQuery(q)) {
            return "Cấu hình card rời hiệu năng cao xử lý mượt dựng phim Premiere 2K/4K, Photoshop, AutoCAD 2D/3D và render nặng.";
        }
        return "Ước tính hiệu năng 1080p (tham khảo): **LOL / Valorant / CS2 ~180–280+ FPS** (High), **PUBG / GTA V ~100–140 FPS** (High), **game AAA nặng ~65–100 FPS** (High + DLSS), làm đồ họa/dựng phim rất mượt.";
    }

    private static String buildMidGpuEstimate(String targetGame, String q) {
        if (targetGame != null) {
            return switch (targetGame) {
                case "Valorant", "Liên Minh Huyền Thoại (LOL)", "FC Online" ->
                        "Ước tính chơi **" + targetGame + "** đạt khoảng **170–250 FPS** (1080p High; tham khảo tùy thiết lập).";
                case "CS2" ->
                        "Ước tính chơi **CS2** đạt khoảng **130–180 FPS** (1080p Medium–High; tham khảo tùy thiết lập).";
                case "PUBG", "GTA V", "Apex Legends", "Genshin Impact" ->
                        "Ước tính chơi **" + targetGame + "** đạt khoảng **85–120 FPS** (1080p High; Genshin 60 FPS ổn định).";
                default ->
                        "Ước tính chơi **" + targetGame + "** đạt khoảng **55–80 FPS** (1080p Medium–High bật DLSS; tham khảo tùy thiết lập).";
            };
        }
        if (isCreativeQuery(q)) {
            return "Cấu hình card rời tầm trung đáp ứng mượt Premiere Full HD/2K, Photoshop, CapCut và AutoCAD 2D/3D.";
        }
        return "Ước tính hiệu năng 1080p (tham khảo): **LOL / Valorant ~170–250 FPS**, **CS2 / PUBG / GTA V ~85–120 FPS** (Medium–High), **game AAA ~55–80 FPS** (bật DLSS), dựng video & đồ họa tốt.";
    }

    private static String buildEntryGpuEstimate(String targetGame, String q) {
        if (targetGame != null) {
            return switch (targetGame) {
                case "Valorant", "Liên Minh Huyền Thoại (LOL)", "FC Online" ->
                        "Ước tính chơi **" + targetGame + "** đạt khoảng **130–190 FPS** (1080p Medium–High; tham khảo tùy thiết lập).";
                case "CS2" ->
                        "Ước tính chơi **CS2** đạt khoảng **90–130 FPS** (1080p Low–Medium; tham khảo tùy thiết lập).";
                case "PUBG", "GTA V", "Apex Legends", "Genshin Impact" ->
                        "Ước tính chơi **" + targetGame + "** đạt khoảng **65–95 FPS** (1080p Medium; Genshin 60 FPS mượt).";
                default ->
                        "Ước tính chơi **" + targetGame + "** đạt khoảng **40–55 FPS** (1080p Low–Medium; với game AAA nặng nên giảm thiết lập để ổn định).";
            };
        }
        if (isCreativeQuery(q)) {
            return "Có card đồ họa rời phổ thông nên làm tốt Photoshop, Illustrator, CapCut, Premiere 1080p và AutoCAD 2D/3D vừa.";
        }
        return "Ước tính hiệu năng 1080p (tham khảo): **LOL / Valorant / FC Online ~130–190 FPS**, **CS2 / PUBG / GTA V ~65–95 FPS** (Medium), **game AAA ~40–55 FPS** (Low–Medium), đồ họa 2D & dựng clip 1080p ổn.";
    }

    private static String buildIgpuEstimate(String targetGame, String q, boolean has16GbPlus) {
        String ramHint = has16GbPlus ? "" : " (nâng/chọn RAM 16GB sẽ ổn định FPS hơn)";
        if (targetGame != null) {
            return switch (targetGame) {
                case "Liên Minh Huyền Thoại (LOL)", "FC Online" ->
                        "Máy dùng đồ họa tích hợp (iGPU), ước tính chơi **" + targetGame + "** đạt khoảng **65–100 FPS** (1080p Low–Medium" + ramHint + "; tham khảo tùy thiết lập).";
                case "Valorant" ->
                        "Máy dùng đồ họa tích hợp (iGPU), ước tính chơi **Valorant** đạt khoảng **60–90 FPS** (1080p Low" + ramHint + "; tham khảo tùy thiết lập).";
                case "CS2", "PUBG", "GTA V", "Apex Legends", "Genshin Impact" ->
                        "Máy dùng đồ họa tích hợp (iGPU), với **" + targetGame + "** chỉ đạt khoảng **30–45 FPS** ở 720p/1080p Low — dễ hụt FPS khi giao tranh, bạn nên cân nhắc dòng Laptop/PC có card rời RTX nếu chơi thường xuyên.";
                default ->
                        "Máy dùng đồ họa tích hợp (iGPU) thiên về học tập/văn phòng, **không phù hợp** chơi **" + targetGame + "** (dưới 30 FPS). Bạn nên chọn máy có card rời RTX 3050/4060 trở lên.";
            };
        }
        if (isCreativeQuery(q)) {
            return "Máy dùng đồ họa tích hợp (iGPU): chạy mượt học tập, văn phòng, lập trình, Photoshop/Canva/CapCut cơ bản và AutoCAD 2D nhẹ; chưa phù hợp dựng 3D/render nặng.";
        }
        return "Máy dùng đồ họa tích hợp (iGPU — thiên về văn phòng/học tập): ước tính **LOL / FC Online ~65–100 FPS** (Low–Medium), **Valorant ~60–90 FPS** (Low" + ramHint + "); không khuyến nghị PUBG / CS2 / game AAA nặng.";
    }

    private static boolean isCreativeQuery(String q) {
        if (q == null) return false;
        String padded = " " + q + " ";
        for (String kw : List.of("do hoa", "render", "premiere", "photoshop", "autocad", "cad", "blender", "capcut", "lap trinh", "code")) {
            if (padded.contains(" " + kw + " ")) return true;
        }
        return false;
    }

    private static String detectSpecificGameLabel(String normalizedAlnum) {
        if (normalizedAlnum == null) return null;
        String p = " " + normalizedAlnum + " ";
        if (p.contains(" valorant ") || p.contains(" valo ")) return "Valorant";
        if (p.contains(" lol ") || p.contains(" lmht ") || p.contains(" lien minh ")) return "Liên Minh Huyền Thoại (LOL)";
        if (p.contains(" fc online ") || p.contains(" fconline ") || p.contains(" fifa ") || p.contains(" fo4 ")) return "FC Online";
        if (p.contains(" cs2 ") || p.contains(" csgo ") || p.contains(" counter strike ")) return "CS2";
        if (p.contains(" pubg ")) return "PUBG";
        if (p.contains(" gta ") || p.contains(" gtav ") || p.contains(" gta5 ")) return "GTA V";
        if (p.contains(" genshin ")) return "Genshin Impact";
        if (p.contains(" apex ")) return "Apex Legends";
        if (p.contains(" wukong ") || p.contains(" black myth ")) return "Black Myth: Wukong";
        if (p.contains(" cyberpunk ")) return "Cyberpunk 2077";
        if (p.contains(" elden ring ")) return "Elden Ring";
        return null;
    }

    private static HardwareTier detectTier(String rawLower) {
        if (HIGH_GPU_PATTERN.matcher(rawLower).find()) {
            return HardwareTier.HIGH_DGPU;
        }
        if (MID_RTX4050_PATTERN.matcher(rawLower).find()) {
            return HardwareTier.MID_RTX4050;
        }
        if (ENTRY_DGPU_PATTERN.matcher(rawLower).find()) {
            return HardwareTier.ENTRY_DGPU;
        }
        return HardwareTier.IGPU;
    }

    private static int scoreHardwareForWorkload(ProductWithStock item, boolean preferDgpu) {
        Products p = item.product();
        String raw = ((p.getNameProduct() != null ? p.getNameProduct() : "") + " "
                + (p.getSpecs() != null ? p.getSpecs() : "")).toLowerCase(Locale.ROOT);
        HardwareTier tier = detectTier(raw);
        int tierScore = switch (tier) {
            case HIGH_DGPU -> preferDgpu ? 40 : 25;
            case MID_RTX4050 -> preferDgpu ? 35 : 30;
            case ENTRY_DGPU -> 28;
            case IGPU -> preferDgpu ? 5 : 20;
        };
        int stockBonus = item.inStock() ? 50 : 0;
        return stockBonus + tierScore;
    }

    private static boolean isMonitor(String rawLower) {
        return rawLower.contains("màn hình") || rawLower.contains("man hinh") || rawLower.contains("monitor");
    }

    private static boolean isAccessory(String rawLower, Products p) {
        if (p.getCategories() != null && p.getCategories().getGroupType() != null
                && "ACCESSORY".equalsIgnoreCase(p.getCategories().getGroupType().trim())) {
            return true;
        }
        for (String kw : List.of("chuột", "bàn phím", "tai nghe", "balo", "túi chống sốc", "khăn", "tô vít", "dụng cụ", "cáp", "hub", "lót chuột")) {
            if (rawLower.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAccessoryOrMonitor(Products p) {
        if (p == null) return true;
        String raw = ((p.getNameProduct() != null ? p.getNameProduct() : "") + " "
                + (p.getCategories() != null && p.getCategories().getNameCategories() != null
                        ? p.getCategories().getNameCategories() : "")).toLowerCase(Locale.ROOT);
        return isMonitor(raw) || isAccessory(raw, p);
    }

    private enum HardwareTier {
        HIGH_DGPU,
        MID_RTX4050,
        ENTRY_DGPU,
        IGPU
    }
}
