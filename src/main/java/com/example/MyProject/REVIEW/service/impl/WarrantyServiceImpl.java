package com.example.MyProject.REVIEW.service.impl;

import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.service.WebNotificationService;
import com.example.MyProject.ORDER.entity.OrderItem;
import com.example.MyProject.ORDER.entity.Orders;
import com.example.MyProject.ORDER.service.OrdersService;
import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.REVIEW.dto.warranty.WarrantyCardResponse;
import com.example.MyProject.REVIEW.dto.warranty.WarrantyClaimRequest;
import com.example.MyProject.REVIEW.dto.warranty.WarrantyClaimResponse;
import com.example.MyProject.REVIEW.entity.WarrantyClaim;
import com.example.MyProject.REVIEW.repository.WarrantyClaimRepository;
import com.example.MyProject.REVIEW.service.WarrantyService;
import com.example.MyProject.common.PhoneValidator;
import com.example.MyProject.common.SecurityUtils;
import com.example.MyProject.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class WarrantyServiceImpl implements WarrantyService {

    private final WarrantyClaimRepository warrantyClaimRepository;
    private final OrdersService ordersService;
    private final WebNotificationService webNotificationService;

    @Autowired
    public WarrantyServiceImpl(
            WarrantyClaimRepository warrantyClaimRepository,
            OrdersService ordersService,
            WebNotificationService webNotificationService
    ) {
        this.warrantyClaimRepository = warrantyClaimRepository;
        this.ordersService = ordersService;
        this.webNotificationService = webNotificationService;
    }

    public WarrantyServiceImpl(WarrantyClaimRepository warrantyClaimRepository, OrdersService ordersService) {
        this(warrantyClaimRepository, ordersService, null);
    }

    private static final int DEFAULT_WARRANTY_MONTHS = 24;

    @Transactional(readOnly = true)
    @Override
    public List<WarrantyCardResponse> getMyWarrantyCards() {
        Account account = SecurityUtils.requireCurrentAccount();
        List<Orders> orders = ordersService.findOrdersWithDetailsByAccount(account.getId());

        List<WarrantyCardResponse> cards = new ArrayList<>();
        for (Orders order : orders) {
            if (!"COMPLETED".equalsIgnoreCase(order.getStatus()) && !"PAID".equalsIgnoreCase(order.getStatus())) {
                continue;
            }
            cards.addAll(buildCardsFromOrder(order));
        }
        return cards;
    }

    @Transactional(readOnly = true)
    @Override
    public List<WarrantyCardResponse> lookupWarranty(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            throw new BusinessException("Vui lòng nhập mã bảo hành (Serial) hoặc mã đơn hàng");
        }
        String clean = keyword.trim().toUpperCase(Locale.ROOT);

        Account account = SecurityUtils.requireCurrentAccount();
        boolean isAdmin = account.getRole() != null
                && Arrays.stream(account.getRole().split(","))
                .map(String::trim)
                .anyMatch(role -> "ADMIN".equalsIgnoreCase(role) || "ROLE_ADMIN".equalsIgnoreCase(role));

        Long orderId = null;
        Long filterProductId = null;
        Integer filterUnitNumber = null;

        Pattern bhPattern = Pattern.compile("^BH-(\\d+)-(\\d+)(?:-(\\d+))?$");
        Matcher bhMatcher = bhPattern.matcher(clean);
        if (bhMatcher.matches()) {
            orderId = Long.parseLong(bhMatcher.group(1));
            filterProductId = Long.parseLong(bhMatcher.group(2));
            if (bhMatcher.group(3) != null) {
                filterUnitNumber = Integer.parseInt(bhMatcher.group(3));
            }
        } else {
            Pattern numPattern = Pattern.compile("(\\d+)");
            Matcher numMatcher = numPattern.matcher(clean);
            if (numMatcher.find()) {
                orderId = Long.parseLong(numMatcher.group(1));
            }
        }

        if (orderId == null) {
            return List.of();
        }

        Orders order = ordersService.findOrderForWarrantyLookup(orderId, account.getId(), isAdmin).orElse(null);
        if (order == null) return List.of();
        if (!"COMPLETED".equalsIgnoreCase(order.getStatus()) && !"PAID".equalsIgnoreCase(order.getStatus())) {
            return List.of();
        }

        Long finalFilterProductId = filterProductId;
        Integer finalFilterUnitNumber = filterUnitNumber;
        return buildCardsFromOrder(order).stream()
                .filter(c -> finalFilterProductId == null || c.productId().equals(finalFilterProductId))
                .filter(c -> finalFilterUnitNumber == null || c.unitNumber().equals(finalFilterUnitNumber))
                .toList();
    }

    @Transactional
    @Override
    public WarrantyClaimResponse createClaim(WarrantyClaimRequest request) {
        Account account = SecurityUtils.requireCurrentAccount();

        if (request.orderId() == null || request.productId() == null) {
            throw new BusinessException("Vui lòng chọn đơn hàng và sản phẩm cần bảo hành");
        }
        if (request.description() == null || request.description().isBlank()) {
            throw new BusinessException("Vui lòng mô tả chi tiết tình trạng lỗi của thiết bị");
        }
        int unitNumber = request.unitNumber() != null ? request.unitNumber() : 1;
        if (unitNumber < 1) {
            throw new BusinessException("Số thứ tự thiết bị phải lớn hơn 0");
        }
        String normalizedPhone = PhoneValidator.validateAndNormalize(request.contactPhone());

        Orders order = ordersService.requireOrderForWarrantyClaim(request.orderId(), account.getId());

        if (!"COMPLETED".equalsIgnoreCase(order.getStatus()) && !"PAID".equalsIgnoreCase(order.getStatus())) {
            throw new BusinessException("Chỉ những đơn hàng đã hoàn tất thanh toán mới được kích hoạt bảo hành");
        }

        OrderItem matchedItem = order.getOrderItems().stream()
                .filter(item -> item.getProducts() != null && item.getProducts().getId().equals(request.productId()))
                .findFirst()
                .orElseThrow(() -> new BusinessException("Sản phẩm không tồn tại trong đơn hàng này"));

        Products product = matchedItem.getProducts();
        int productQuantity = order.getOrderItems().stream()
                .filter(item -> item.getProducts() != null && item.getProducts().getId().equals(request.productId()))
                .mapToInt(item -> item.getQuantity() != null ? item.getQuantity() : 0)
                .sum();
        if (unitNumber > productQuantity) {
            throw new BusinessException("Số thứ tự thiết bị không tồn tại trong đơn hàng");
        }
        LocalDateTime purchaseDate = getWarrantyStartDate(order);
        int warrantyMonths = resolveWarrantyMonths(product);
        LocalDateTime expireDate = purchaseDate.plusMonths(warrantyMonths);

        if (!expireDate.isAfter(LocalDateTime.now())) {
            throw new BusinessException("Sản phẩm này đã hết thời hạn bảo hành vào ngày " + expireDate.toLocalDate());
        }

        warrantyClaimRepository.findFirstByOrderIdAndProductIdAndUnitNumberAndStatusIn(
                order.getId(),
                product.getId(),
                unitNumber,
                List.of("PENDING", "RECEIVED", "REPAIRING")
        ).ifPresent(existing -> {
            throw new BusinessException("Thiết bị này đang có một yêu cầu bảo hành đang được xử lý (Mã #" + existing.getId() + ")");
        });

        String serialCode = buildSerialCode(order.getId(), product.getId(), unitNumber);

        WarrantyClaim claim = WarrantyClaim.builder()
                .order(order)
                .product(product)
                .account(account)
                .unitNumber(unitNumber)
                .serialCode(serialCode)
                .issueType(request.issueType() != null && !request.issueType().isBlank() ? request.issueType() : "Lỗi phần cứng / Kỹ thuật")
                .description(request.description().trim())
                .contactPhone(normalizedPhone)
                .status("PENDING")
                .warrantyMonths(warrantyMonths)
                .warrantyExpireDate(expireDate)
                .build();

        WarrantyClaim saved = warrantyClaimRepository.save(claim);
        if (webNotificationService != null) {
            webNotificationService.notifyAccount(
                    account.getId(),
                    "WARRANTY",
                    "Đã tiếp nhận yêu cầu bảo hành " + serialCode,
                    "Yêu cầu bảo hành thiết bị " + product.getNameProduct() + " đã được gửi tới kỹ thuật viên.",
                    "warranty.html"
            );
            webNotificationService.notifyAdmins(
                    "WARRANTY",
                    "Yêu cầu bảo hành mới #" + saved.getId(),
                    "Serial " + serialCode + " (" + product.getNameProduct() + ") vừa gửi yêu cầu kiểm tra bảo hành.",
                    "admin-warranty.html"
            );
        }
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    @Override
    public Page<WarrantyClaimResponse> getMyClaims(Pageable pageable) {
        Account account = SecurityUtils.requireCurrentAccount();
        return warrantyClaimRepository.findByAccountId(account.getId(), pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    @Override
    public Page<WarrantyClaimResponse> getAllClaims(Pageable pageable) {
        return getAllClaims(pageable, null, null);
    }

    @Transactional(readOnly = true)
    @Override
    public Page<WarrantyClaimResponse> getAllClaims(Pageable pageable, String status, String keyword) {
        String normalizedStatus = normalizeClaimStatus(status);
        String normalizedKeyword = normalizeSearchKeyword(keyword);
        Long orderId = parseOrderId(normalizedKeyword);
        return warrantyClaimRepository.searchAdminClaims(
                normalizedStatus, normalizedKeyword, orderId, pageable).map(this::toResponse);
    }

    private String normalizeClaimStatus(String status) {
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status.trim())) {
            return null;
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("PENDING", "RECEIVED", "REPAIRING", "COMPLETED", "REJECTED").contains(normalized)) {
            throw new BusinessException("Trạng thái bảo hành không hợp lệ");
        }
        return normalized;
    }

    private String normalizeSearchKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        String normalized = keyword.trim().replaceFirst("(?i)^(#|DH)\\s*", "").toLowerCase(Locale.ROOT);
        if (normalized.length() > 100) {
            throw new BusinessException("Từ khóa tìm kiếm không được vượt quá 100 ký tự");
        }
        return normalized.isBlank() ? null : normalized;
    }

    private Long parseOrderId(String keyword) {
        if (keyword == null || !keyword.matches("\\d+")) {
            return null;
        }
        try {
            return Long.parseLong(keyword);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    @Transactional
    @Override
    public WarrantyClaimResponse updateClaimStatus(Long id, String status, String adminNote) {
        String upperStatus = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";

        WarrantyClaim claim = warrantyClaimRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Không tìm thấy phiếu yêu cầu bảo hành #" + id));

        String currentStatus = claim.getStatus() != null ? claim.getStatus().trim().toUpperCase(Locale.ROOT) : "";
        if (!currentStatus.equals(upperStatus) && !allowedClaimTransitions(currentStatus).contains(upperStatus)) {
            throw new BusinessException("Không thể chuyển trạng thái bảo hành từ "
                    + currentStatus + " sang " + upperStatus);
        }
        claim.setStatus(upperStatus);
        if (adminNote != null) {
            claim.setAdminNote(adminNote.trim());
        }

        WarrantyClaim saved = warrantyClaimRepository.save(claim);
        if (webNotificationService != null && saved.getAccount() != null) {
            webNotificationService.notifyAccount(
                    saved.getAccount().getId(),
                    "WARRANTY",
                    "Cập nhật bảo hành " + saved.getSerialCode(),
                    "Phiếu bảo hành #" + saved.getId() + " đã chuyển sang trạng thái " + upperStatus
                            + (saved.getAdminNote() != null && !saved.getAdminNote().isBlank() ? ": " + saved.getAdminNote() : "."),
                    "warranty.html"
            );
        }
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public long countPendingClaims() {
        return warrantyClaimRepository.findAll().stream()
                .filter(w -> w.getStatus() == null
                        || (!"COMPLETED".equalsIgnoreCase(w.getStatus()) && !"REJECTED".equalsIgnoreCase(w.getStatus())))
                .count();
    }

    private List<WarrantyCardResponse> buildCardsFromOrder(Orders order) {
        List<WarrantyCardResponse> result = new ArrayList<>();
        if (order.getOrderItems() == null) {
            return result;
        }
        LocalDateTime purchaseDate = getWarrantyStartDate(order);
        LocalDateTime now = LocalDateTime.now();
        Map<Long, Integer> nextUnitByProduct = new HashMap<>();

        for (OrderItem item : order.getOrderItems().stream()
                .sorted(Comparator.comparing(item -> item.getId() == null ? Long.MAX_VALUE : item.getId()))
                .toList()) {
            Products p = item.getProducts();
            if (p == null) continue;

            int months = resolveWarrantyMonths(p);
            LocalDateTime expireDate = purchaseDate.plusMonths(months);
            long remainingDays = Math.max(0, Duration.between(now, expireDate).toDays());
            String status = expireDate.isAfter(now) ? "ACTIVE" : "EXPIRED";
            int quantity = item.getQuantity() != null ? item.getQuantity() : 0;
            int firstUnitNumber = nextUnitByProduct.getOrDefault(p.getId(), 0) + 1;
            for (int unitNumber = firstUnitNumber; unitNumber < firstUnitNumber + quantity; unitNumber++) {
                result.add(new WarrantyCardResponse(
                        order.getId(),
                        p.getId(),
                        p.getNameProduct(),
                        p.getImage(),
                        1,
                        unitNumber,
                        buildSerialCode(order.getId(), p.getId(), unitNumber),
                        purchaseDate,
                        expireDate,
                        months,
                        remainingDays,
                        status
                ));
            }
            nextUnitByProduct.put(p.getId(), firstUnitNumber + quantity - 1);
        }
        return result;
    }

    private LocalDateTime getWarrantyStartDate(Orders order) {
        if (order.getPaidAt() == null) {
            throw new BusinessException("Đơn hàng chưa có thời điểm thanh toán được ghi nhận");
        }
        return order.getPaidAt();
    }

    private List<String> allowedClaimTransitions(String currentStatus) {
        return switch (currentStatus) {
            case "PENDING" -> List.of("RECEIVED", "REJECTED");
            case "RECEIVED" -> List.of("REPAIRING", "COMPLETED", "REJECTED");
            case "REPAIRING" -> List.of("COMPLETED", "REJECTED");
            default -> List.of();
        };
    }

    private int resolveWarrantyMonths(Products product) {
        if (product.getWarrantyMonths() != null && product.getWarrantyMonths() > 0) {
            return product.getWarrantyMonths();
        }
        if (product.getCategories() != null && product.getCategories().getNameCategories() != null) {
            String cat = product.getCategories().getNameCategories().toLowerCase(Locale.ROOT);
            if (cat.contains("cpu") || cat.contains("main") || cat.contains("vga") || cat.contains("ram") || cat.contains("ssd") || cat.contains("pc")) {
                return 36;
            }
            if (cat.contains("phụ kiện") || cat.contains("chuột") || cat.contains("phím") || cat.contains("tai nghe")) {
                return 12;
            }
        }
        return DEFAULT_WARRANTY_MONTHS;
    }

    private String buildSerialCode(Long orderId, Long productId, int unitNumber) {
        return String.format("BH-%d-%d-%d", orderId, productId, unitNumber);
    }

    private WarrantyClaimResponse toResponse(WarrantyClaim claim) {
        return new WarrantyClaimResponse(
                claim.getId(),
                claim.getOrder() != null ? claim.getOrder().getId() : null,
                claim.getProduct() != null ? claim.getProduct().getId() : null,
                claim.getProduct() != null ? claim.getProduct().getNameProduct() : null,
                claim.getProduct() != null ? claim.getProduct().getImage() : null,
                claim.getAccount() != null ? claim.getAccount().getId() : null,
                claim.getAccount() != null ? claim.getAccount().getGmail() : null,
                claim.getUnitNumber(),
                claim.getSerialCode(),
                claim.getIssueType(),
                claim.getDescription(),
                claim.getContactPhone(),
                claim.getStatus(),
                claim.getAdminNote(),
                claim.getWarrantyMonths(),
                claim.getWarrantyExpireDate(),
                claim.getCreatedAt(),
                claim.getUpdatedAt()
        );
    }
}
