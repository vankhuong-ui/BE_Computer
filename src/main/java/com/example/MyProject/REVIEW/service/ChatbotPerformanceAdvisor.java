package com.example.MyProject.REVIEW.service;

import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.REVIEW.service.ChatbotCatalogMatcher.ProductWithStock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Universal Spec-to-Requirement Analyzer grounded strictly in each product's actual
 * CPU / GPU / RAM / SSD / Display specs in the catalog.
 * Handles gaming/FPS estimates as well as study, office/accounting, programming/VM/Docker,
 * 2D/3D design, video editing, portability, and upgradeability questions without fabricating specs.
 */
public final class ChatbotPerformanceAdvisor {

    private static final Set<String> PERFORMANCE_NOISE_TOKENS = Set.copyOf(List.of(
            "fps", "frame", "hz", "game", "gaming", "choi", "chien", "cay", "muot", "on", "tot",
            "lag", "giat", "nong", "mat", "setting", "max", "low", "medium", "high", "ultra", "fullhd", "1080p",
            "valorant", "valo", "lol", "lmht", "lien", "minh", "huyen", "thoai",
            "cs2", "csgo", "counter", "strike", "pubg", "gta", "gtav", "gta5",
            "fifa", "fc", "fconline", "fo4", "dota", "dota2", "genshin", "impact", "honkai",
            "naraka", "apex", "overwatch", "minecraft", "roblox",
            "wukong", "black", "myth", "cyberpunk", "elden", "ring", "aaa",
            "do", "hoa", "thiet", "ke", "render", "dung", "phim", "video", "edit",
            "premiere", "photoshop", "pts", "illustrator", "ai", "capcut", "lightroom", "davinci", "canva", "figma",
            "autocad", "cad", "revit", "sketchup", "blender", "solidworks", "3ds", "3d", "2d",
            "code", "coding", "lap", "trinh", "it", "cntt", "docker", "android", "studio", "vmware", "ao",
            "excel", "word", "office", "misa", "toan", "van", "phong", "hoc", "tap", "sinh", "vien",
            "dap", "ung", "phu", "hop", "nhu", "cau", "tac", "vu", "chay", "nang", "cap", "du", "khong",
            "pin", "mong", "nhe", "mang", "di", "stream", "livestream"
    ));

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
    private static final Pattern RAM_GB_PATTERN = Pattern.compile("(\\d{1,2})\\s*gb(?:\\s*ram|\\s*ddr\\d)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern SSD_PATTERN = Pattern.compile("(\\d{3,4}\\s*gb|\\d\\s*tb)\\s*(?:ssd|nvme)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern REFRESH_HZ_PATTERN = Pattern.compile("(\\d{2,3})\\s*hz", Pattern.CASE_INSENSITIVE);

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
                "lam do hoa", "do hoa", "dung phim", "edit video", "render", "premiere", "davinci",
                "photoshop", "illustrator", "lightroom", "canva", "figma", "autocad", "revit",
                "sketchup", "blender", "solidworks", "capcut",
                "lap trinh", "viet code", "hoc it", "hoc cntt", "docker", "android studio", "may ao", "vmware",
                "van phong", "hoc tap", "ke toan", "excel", "misa",
                "dap ung", "phu hop", "chay duoc", "chay on", "lam duoc", "dung duoc", "co on khong",
                "nang cap", "mong nhe", "mang di hoc", "mang di lam", "livestream")) {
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
                "render", "premiere", "davinci", "blender", "revit", "solidworks", "3d", "chien game nang")) {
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
        boolean prefer16Gb = requires16GbRam(normalizedAlnum);
        return allCatalog.stream()
                .filter(item -> !isAccessoryOrMonitor(item.product()))
                .sorted(Comparator
                        .comparingInt((ProductWithStock item) -> scoreHardwareForWorkload(item, preferDgpu, prefer16Gb))
                        .reversed())
                .limit(Math.max(1, limit))
                .toList();
    }

    /**
     * Builds a concise, factual hardware capability profile from the product's real specs
     * so Groq AI can accurately evaluate ANY user requirement (not limited to fixed game lists).
     */
    public static String buildHardwareProfile(Products product) {
        if (product == null) return "";
        String rawText = combineRawSpecs(product);
        if (isMonitor(product)) {
            int hz = extractRefreshHz(rawText);
            return hz > 0
                    ? "Loại: Màn hình (" + hz + "Hz, hiển thị mượt tới " + hz + " FPS tùy PC/Laptop kết nối)"
                    : "Loại: Màn hình hiển thị (FPS phụ thuộc PC/Laptop kết nối)";
        }
        if (isAccessory(product)) {
            return "Loại: Phụ kiện ngoại vi (hỗ trợ thao tác/âm thanh, không quyết định hiệu năng xử lý của máy)";
        }

        HardwareTier tier = detectTier(rawText);
        int ramGb = extractRamGb(rawText);
        boolean isHighPowerCpu = rawText.contains("hx") || rawText.contains("13500h") || rawText.contains("13420h")
                || rawText.contains("13650") || rawText.contains("13400f") || rawText.contains("12400f")
                || rawText.contains("ryzen 7") || rawText.contains("core i7") || rawText.contains("core i9");

        String gpuClass = switch (tier) {
            case HIGH_DGPU -> "Card rời hiệu năng cao (chiến mượt eSports 180-300+ FPS, AAA 65-100 FPS, dựng phim 2K/4K & 3D)";
            case MID_RTX4050 -> "Card rời tầm trung (eSports 170-250 FPS, PUBG/GTA V 85-120 FPS, Premiere/AutoCAD 2D-3D tốt)";
            case ENTRY_DGPU -> "Card rời phổ thông (eSports 130-190 FPS, PUBG/GTA V 65-95 FPS Medium, đồ họa 2D & dựng clip 1080p ổn)";
            case IGPU -> "Đồ họa tích hợp iGPU (mượt văn phòng/học tập/code web/Photoshop cơ bản, LOL/Valorant ~60-100 FPS Low-Med; hạn chế game nặng & 3D)";
        };
        String ramNote = ramGb >= 16
                ? "RAM " + ramGb + "GB (đa nhiệm tốt, chạy ổn Docker/máy ảo/nhiều tab)"
                : (ramGb > 0
                        ? "RAM " + ramGb + "GB (đủ văn phòng/học tập cơ bản; hơi hạn chế nếu mở máy ảo/Docker/dựng phim nặng)"
                        : "RAM theo thông số máy");
        String cpuNote = isHighPowerCpu ? "CPU hiệu năng tốt" : "CPU tiết kiệm điện / phổ thông";
        return cpuNote + " | " + ramNote + " | " + gpuClass;
    }

    public static String estimateSummary(Products product, String normalizedAlnum) {
        if (product == null) {
            return "";
        }
        String rawText = combineRawSpecs(product);

        if (isMonitor(product)) {
            int hz = extractRefreshHz(rawText);
            return hz > 0
                    ? "Đây là màn hình " + hz + "Hz (không tự tạo FPS; khi nối với PC/Laptop mạnh sẽ hiển thị mượt tối đa " + hz + " FPS)."
                    : "Đây là màn hình hiển thị (không tự quyết định mức FPS; FPS phụ thuộc vào cấu hình PC/Laptop kết nối).";
        }
        if (isAccessory(product)) {
            return "Đây là phụ kiện ngoại vi hỗ trợ thao tác/trải nghiệm sử dụng, không quyết định hiệu năng xử lý hay mức FPS của máy.";
        }

        HardwareTier tier = detectTier(rawText);
        int ramGb = extractRamGb(rawText);
        boolean has16GbPlus = ramGb >= 16;
        String targetGame = detectSpecificGameLabel(normalizedAlnum);

        // 1. Specific game or explicit FPS query
        if (targetGame != null || isExplicitGamingQuery(normalizedAlnum)) {
            return switch (tier) {
                case HIGH_DGPU -> buildHighGpuEstimate(targetGame, normalizedAlnum);
                case MID_RTX4050 -> buildMidGpuEstimate(targetGame, normalizedAlnum);
                case ENTRY_DGPU -> buildEntryGpuEstimate(targetGame, normalizedAlnum);
                case IGPU -> buildIgpuEstimate(targetGame, normalizedAlnum, has16GbPlus);
            };
        }

        // 2. Programming / IT / Docker / VM / Android Studio
        if (isProgrammingOrVmQuery(normalizedAlnum)) {
            if (has16GbPlus) {
                return "**Đáp ứng mượt** học IT, lập trình (VS Code, IntelliJ, web, Python) và chạy ổn Docker / máy ảo cơ bản nhờ RAM " + ramGb + "GB."
                        + (tier == HardwareTier.IGPU ? " Nếu làm AI/Deep Learning hoặc game 3D thì nên chọn máy có card rời RTX." : " Có card rời nên hỗ trợ thêm cả đồ họa/AI cơ bản.");
            }
            return "**Đáp ứng ổn** học lập trình cơ bản (web, C/C++, Java, Python); tuy nhiên RAM " + (ramGb > 0 ? ramGb + "GB" : "8GB")
                    + " sẽ hơi thiếu khi mở đồng thời Docker, Android Studio hoặc máy ảo (nên chọn bản 16GB RAM).";
        }

        // 3. 3D / Heavy Render / AutoCAD / Blender / Premiere
        if (isHeavyCreativeQuery(normalizedAlnum)) {
            return switch (tier) {
                case HIGH_DGPU -> "**Đáp ứng rất tốt** dựng phim Premiere/DaVinci 2K–4K, AutoCAD 3D, Blender, Revit nhờ card đồ họa rời hiệu năng cao" + (has16GbPlus ? " và RAM " + ramGb + "GB." : ".");
                case MID_RTX4050 -> "**Đáp ứng tốt** dựng phim Full HD/2K, AutoCAD 2D/3D và thiết kế đồ họa nhờ card rời tầm trung.";
                case ENTRY_DGPU -> "**Đáp ứng ổn mức vừa** cho Premiere 1080p, AutoCAD 2D/3D cơ bản và chỉnh sửa ảnh; nếu render 3D/4K nặng nên chọn RTX 4060 trở lên.";
                case IGPU -> "**Chưa phù hợp** cho render 3D hoặc dựng phim nặng vì máy dùng đồ họa tích hợp (iGPU); máy chỉ ổn cho AutoCAD 2D nhẹ, Photoshop/CapCut cơ bản.";
            };
        }

        // 4. Office / Study / Accounting (Excel, Word, MISA)
        if (isOfficeOrStudyQuery(normalizedAlnum)) {
            return "**Đáp ứng rất mượt** học tập, văn phòng, Word, Excel, MISA và họp trực tuyến."
                    + (has16GbPlus ? " RAM " + ramGb + "GB giúp mở nhiều tab và file dữ liệu nặng thoải mái." : " Đủ gọn nhẹ cho nhu cầu văn phòng tiêu chuẩn.");
        }

        // 5. General suitability / "máy này đáp ứng được nhu cầu nào?"
        return switch (tier) {
            case HIGH_DGPU -> "**Đáp ứng toàn diện**: chiến mượt game eSports (200+ FPS) & game AAA (65–100 FPS 1080p High), dựng phim 2K/4K, đồ họa 3D và lập trình nặng.";
            case MID_RTX4050 -> "**Đáp ứng rất tốt**: chiến game eSports (~170–250 FPS), PUBG/GTA V (~85–120 FPS), dựng video 1080p/2K, đồ họa và lập trình.";
            case ENTRY_DGPU -> "**Đáp ứng tốt đa nhu cầu**: học tập, lập trình, đồ họa 2D, dựng clip 1080p và chơi game eSports (~130–190 FPS), PUBG/GTA V mức Medium.";
            case IGPU -> "**Phù hợp nhất cho học tập, văn phòng, kế toán, lập trình cơ bản và Photoshop/Canva nhẹ**; có thể giải trí LOL/Valorant ~60–90 FPS (Low), không phù hợp game nặng hay render 3D.";
        };
    }

    private static String buildHighGpuEstimate(String targetGame, String q) {
        if (targetGame != null) {
            return switch (targetGame) {
                case "Valorant", "Liên Minh Huyền Thoại (LOL)", "FC Online" ->
                        "**Đáp ứng rất mượt**: ước tính **" + targetGame + "** đạt **~200–300+ FPS** (1080p High; ước tính tham khảo tùy thiết lập).";
                case "CS2" ->
                        "**Đáp ứng rất mượt**: ước tính **CS2** đạt **~160–230 FPS** (1080p Medium–High; ước tính tham khảo tùy thiết lập).";
                case "PUBG", "GTA V", "Apex Legends", "Genshin Impact" ->
                        "**Đáp ứng mượt**: ước tính **" + targetGame + "** đạt **~100–140 FPS** (1080p High; Genshin 60 FPS ổn định; ước tính tham khảo).";
                default ->
                        "**Đáp ứng tốt**: ước tính **" + targetGame + "** đạt **~65–100 FPS** (1080p High bật DLSS/FSR; ước tính tham khảo tùy thiết lập).";
            };
        }
        return "Ước tính 1080p (tham khảo): **LOL / Valorant / CS2 ~180–280+ FPS**, **PUBG / GTA V ~100–140 FPS**, **game AAA ~65–100 FPS** (High + DLSS).";
    }

    private static String buildMidGpuEstimate(String targetGame, String q) {
        if (targetGame != null) {
            return switch (targetGame) {
                case "Valorant", "Liên Minh Huyền Thoại (LOL)", "FC Online" ->
                        "**Đáp ứng rất mượt**: ước tính **" + targetGame + "** đạt **~170–250 FPS** (1080p High; ước tính tham khảo).";
                case "CS2" ->
                        "**Đáp ứng mượt**: ước tính **CS2** đạt **~130–180 FPS** (1080p Medium–High; ước tính tham khảo).";
                case "PUBG", "GTA V", "Apex Legends", "Genshin Impact" ->
                        "**Đáp ứng mượt**: ước tính **" + targetGame + "** đạt **~85–120 FPS** (1080p High; Genshin 60 FPS ổn định).";
                default ->
                        "**Đáp ứng ổn**: ước tính **" + targetGame + "** đạt **~55–80 FPS** (1080p Medium–High bật DLSS; ước tính tham khảo).";
            };
        }
        return "Ước tính 1080p (tham khảo): **LOL / Valorant ~170–250 FPS**, **CS2 / PUBG / GTA V ~85–120 FPS**, **game AAA ~55–80 FPS** (DLSS).";
    }

    private static String buildEntryGpuEstimate(String targetGame, String q) {
        if (targetGame != null) {
            return switch (targetGame) {
                case "Valorant", "Liên Minh Huyền Thoại (LOL)", "FC Online" ->
                        "**Đáp ứng mượt**: ước tính **" + targetGame + "** đạt **~130–190 FPS** (1080p Medium–High; ước tính tham khảo).";
                case "CS2" ->
                        "**Đáp ứng ổn**: ước tính **CS2** đạt **~90–130 FPS** (1080p Low–Medium; ước tính tham khảo).";
                case "PUBG", "GTA V", "Apex Legends", "Genshin Impact" ->
                        "**Đáp ứng ổn mức vừa**: ước tính **" + targetGame + "** đạt **~65–95 FPS** (1080p Medium; ước tính tham khảo).";
                default ->
                        "**Đáp ứng mức cơ bản**: ước tính **" + targetGame + "** đạt **~40–55 FPS** (1080p Low–Medium; nên giảm thiết lập để ổn định).";
            };
        }
        return "Ước tính 1080p (tham khảo): **LOL / Valorant ~130–190 FPS**, **CS2 / PUBG / GTA V ~65–95 FPS** (Medium), **game AAA ~40–55 FPS** (Low–Medium).";
    }

    private static String buildIgpuEstimate(String targetGame, String q, boolean has16GbPlus) {
        String ramHint = has16GbPlus ? "" : " (RAM 16GB sẽ ổn định hơn)";
        if (targetGame != null) {
            return switch (targetGame) {
                case "Liên Minh Huyền Thoại (LOL)", "FC Online" ->
                        "**Đáp ứng ổn ở mức nhẹ** (iGPU): ước tính **" + targetGame + "** đạt **~65–100 FPS** (1080p Low–Medium" + ramHint + "; tham khảo).";
                case "Valorant" ->
                        "**Đáp ứng ổn ở mức nhẹ** (iGPU): ước tính **Valorant** đạt **~60–90 FPS** (1080p Low" + ramHint + "; tham khảo).";
                case "CS2", "PUBG", "GTA V", "Apex Legends", "Genshin Impact" ->
                        "**Chưa phù hợp** (máy dùng iGPU): **" + targetGame + "** chỉ khoảng **30–45 FPS** Low, dễ giật lag; bạn nên chọn máy có card rời RTX.";
                default ->
                        "**Chưa phù hợp** (máy dùng iGPU văn phòng): không đủ chạy mượt **" + targetGame + "** (<30 FPS); nên chọn dòng có card rời RTX 3050/4060.";
            };
        }
        return "Máy dùng đồ họa tích hợp (iGPU): chơi nhẹ **LOL / FC Online ~65–100 FPS**, **Valorant ~60–90 FPS** (Low" + ramHint + "); không khuyến nghị PUBG / CS2 / game AAA.";
    }

    private static boolean isExplicitGamingQuery(String q) {
        if (q == null) return false;
        String padded = " " + q + " ";
        for (String kw : List.of("fps", "choi game", "chien game", "game", "max setting")) {
            if (padded.contains(" " + kw + " ")) return true;
        }
        return false;
    }

    private static boolean isProgrammingOrVmQuery(String q) {
        if (q == null) return false;
        String padded = " " + q + " ";
        for (String kw : List.of("lap trinh", "code", "hoc it", "hoc cntt", "docker", "android studio", "may ao", "vmware")) {
            if (padded.contains(" " + kw + " ")) return true;
        }
        return false;
    }

    private static boolean isHeavyCreativeQuery(String q) {
        if (q == null) return false;
        String padded = " " + q + " ";
        for (String kw : List.of("do hoa", "render", "premiere", "davinci", "autocad", "cad", "revit", "sketchup", "blender", "solidworks", "dung phim", "edit video", "photoshop", "capcut")) {
            if (padded.contains(" " + kw + " ")) return true;
        }
        return false;
    }

    private static boolean isOfficeOrStudyQuery(String q) {
        if (q == null) return false;
        String padded = " " + q + " ";
        for (String kw : List.of("van phong", "hoc tap", "ke toan", "excel", "word", "misa", "sinh vien")) {
            if (padded.contains(" " + kw + " ")) return true;
        }
        return false;
    }

    private static boolean requires16GbRam(String q) {
        if (q == null) return false;
        String padded = " " + q + " ";
        for (String kw : List.of("docker", "android studio", "may ao", "vmware", "premiere", "davinci", "blender", "revit", "render", "pubg", "aaa")) {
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

    private static String combineRawSpecs(Products product) {
        return ((product.getNameProduct() != null ? product.getNameProduct() : "") + " "
                + (product.getSpecs() != null ? product.getSpecs() : "") + " "
                + (product.getCategories() != null && product.getCategories().getNameCategories() != null
                        ? product.getCategories().getNameCategories() : ""))
                .toLowerCase(Locale.ROOT);
    }

    private static int extractRamGb(String rawLower) {
        Matcher m = RAM_GB_PATTERN.matcher(rawLower);
        int best = 0;
        while (m.find()) {
            int val = Integer.parseInt(m.group(1));
            if (val == 4 || val == 8 || val == 12 || val == 16 || val == 24 || val == 32 || val == 64) {
                best = Math.max(best, val);
            }
        }
        return best;
    }

    private static int extractRefreshHz(String rawLower) {
        Matcher m = REFRESH_HZ_PATTERN.matcher(rawLower);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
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

    private static int scoreHardwareForWorkload(ProductWithStock item, boolean preferDgpu, boolean prefer16Gb) {
        Products p = item.product();
        String raw = combineRawSpecs(p);
        HardwareTier tier = detectTier(raw);
        int tierScore = switch (tier) {
            case HIGH_DGPU -> preferDgpu ? 40 : 25;
            case MID_RTX4050 -> preferDgpu ? 35 : 30;
            case ENTRY_DGPU -> 28;
            case IGPU -> preferDgpu ? 5 : 22;
        };
        int ramBonus = (prefer16Gb && extractRamGb(raw) >= 16) ? 12 : 0;
        int stockBonus = item.inStock() ? 50 : 0;
        return stockBonus + tierScore + ramBonus;
    }

    private static boolean isMonitor(Products p) {
        if (p == null) return false;
        String name = p.getNameProduct() != null ? p.getNameProduct().toLowerCase(Locale.ROOT) : "";
        String cat = (p.getCategories() != null && p.getCategories().getNameCategories() != null)
                ? p.getCategories().getNameCategories().toLowerCase(Locale.ROOT) : "";
        String group = (p.getCategories() != null && p.getCategories().getGroupType() != null)
                ? p.getCategories().getGroupType().trim().toUpperCase(Locale.ROOT) : "";

        // Never treat a Laptop or Desktop PC as a standalone monitor just because its specs mention "Màn hình 15.6 inch"
        if (name.contains("laptop") || name.contains("macbook")
                || name.startsWith("pc ") || name.contains("bộ pc") || name.contains("máy tính bàn")) {
            return false;
        }
        return name.contains("màn hình") || name.contains("man hinh") || name.contains("monitor")
                || cat.contains("màn hình") || cat.contains("man hinh") || cat.contains("monitor");
    }

    private static boolean isAccessory(Products p) {
        if (p == null) return false;
        String name = p.getNameProduct() != null ? p.getNameProduct().toLowerCase(Locale.ROOT) : "";
        String cat = (p.getCategories() != null && p.getCategories().getNameCategories() != null)
                ? p.getCategories().getNameCategories().toLowerCase(Locale.ROOT) : "";
        String group = (p.getCategories() != null && p.getCategories().getGroupType() != null)
                ? p.getCategories().getGroupType().trim().toUpperCase(Locale.ROOT) : "";

        if ("ACCESSORY".equals(group)) {
            return true;
        }
        String nameAndCat = name + " " + cat;
        for (String kw : List.of("balo", "túi chống sốc", "ram laptop", "ram pc", "ổ cứng", "ssd gắn ngoài",
                "chuột", "bàn phím", "tai nghe", "khăn", "tô vít", "dụng cụ", "cáp", "hub", "lót chuột", "sạc laptop", "đế tản nhiệt")) {
            if (nameAndCat.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAccessoryOrMonitor(Products p) {
        if (p == null) return true;
        return isMonitor(p) || isAccessory(p);
    }

    private enum HardwareTier {
        HIGH_DGPU,
        MID_RTX4050,
        ENTRY_DGPU,
        IGPU
    }
}
