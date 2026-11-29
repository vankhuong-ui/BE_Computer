package com.example.MyProject.ORDER.service.impl;

import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.entity.Useraddresses;
import com.example.MyProject.AUTH.service.UseraddressService;
import com.example.MyProject.AUTH.service.WebNotificationService;
import com.example.MyProject.ORDER.dto.orderItem.OrderItemRequest;
import com.example.MyProject.ORDER.dto.orders.OrdersRequest;
import com.example.MyProject.ORDER.dto.orders.OrdersResponse;
import com.example.MyProject.ORDER.entity.OrderItem;
import com.example.MyProject.ORDER.entity.Orders;
import com.example.MyProject.ORDER.mapper.OrdersMapper;
import com.example.MyProject.ORDER.repository.CartRepository;
import com.example.MyProject.ORDER.repository.OrdersRepository;
import com.example.MyProject.ORDER.service.OrderNotificationService;
import com.example.MyProject.ORDER.service.OrdersService;
import com.example.MyProject.ORDER.service.RedisCartService;
import com.example.MyProject.PRODUCT.entity.Branch;
import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.PRODUCT.service.BranchService;
import com.example.MyProject.PRODUCT.service.InventoryService;
import com.example.MyProject.PRODUCT.service.ProductService;
import com.example.MyProject.common.exception.BusinessException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class OrdersServiceImpl implements OrdersService {

    private final OrdersMapper ordersMapper;
    private final OrdersRepository ordersRepository;
    private final CartRepository cartRepository;
    private final RedisCartService redisCartService;
    private final OrderNotificationService orderNotificationService;
    private final UseraddressService useraddressService;
    private final ProductService productService;
    private final BranchService branchService;
    private final InventoryService inventoryService;
    private final WebNotificationService webNotificationService;

    @Autowired
    public OrdersServiceImpl(
            OrdersMapper ordersMapper,
            OrdersRepository ordersRepository,
            CartRepository cartRepository,
            RedisCartService redisCartService,
            OrderNotificationService orderNotificationService,
            UseraddressService useraddressService,
            ProductService productService,
            BranchService branchService,
            InventoryService inventoryService,
            WebNotificationService webNotificationService
    ) {
        this.ordersMapper = ordersMapper;
        this.ordersRepository = ordersRepository;
        this.cartRepository = cartRepository;
        this.redisCartService = redisCartService;
        this.orderNotificationService = orderNotificationService;
        this.useraddressService = useraddressService;
        this.productService = productService;
        this.branchService = branchService;
        this.inventoryService = inventoryService;
        this.webNotificationService = webNotificationService;
    }

    public OrdersServiceImpl(
            OrdersMapper ordersMapper,
            OrdersRepository ordersRepository,
            CartRepository cartRepository,
            RedisCartService redisCartService,
            OrderNotificationService orderNotificationService,
            UseraddressService useraddressService,
            ProductService productService,
            BranchService branchService,
            InventoryService inventoryService
    ) {
        this(ordersMapper, ordersRepository, cartRepository, redisCartService, orderNotificationService,
                useraddressService, productService, branchService, inventoryService, null);
    }

    @Transactional
    @Override
    public void createOrser(OrdersRequest request) {
        if (request == null) {
            throw new BusinessException("Thông tin đơn hàng không được null");
        }
        if (request.orderItems() == null || request.orderItems().isEmpty()) {
            throw new BusinessException("Đơn hàng phải có ít nhất một sản phẩm");
        }

        Account account = getCurrentAccount();
        Long accountId = account.getId();
        boolean isStorePickup = "STORE_PICKUP".equalsIgnoreCase(request.fulfillmentType());

        Branch pickupBranch = null;
        String pickupSummary = null;
        if (isStorePickup) {
            if (request.pickupBranchId() == null) {
                throw new BusinessException("Vui lòng chọn cơ sở cửa hàng để đến nhận máy");
            }
            pickupBranch = branchService.requireActiveBranch(request.pickupBranchId());
            pickupSummary = "Nhận tại cửa hàng: " + pickupBranch.getName() + " (" + pickupBranch.getAddress() + ")";
        }

        Useraddresses address = useraddressService.resolveAddressForOrder(
                account,
                request.AddressesId(),
                isStorePickup,
                request.receiverName(),
                request.receiverPhone(),
                pickupSummary
        );

        Orders order = new Orders();
        order.setUseraddresses(address);
        order.setFulfillmentType(isStorePickup ? "STORE_PICKUP" : "HOME_DELIVERY");
        order.setPickupBranch(pickupBranch);
        order.setReceiverName(request.receiverName() != null && !request.receiverName().isBlank()
                ? request.receiverName().trim()
                : address.getUsername());
        order.setReceiverPhone(request.receiverPhone() != null && !request.receiverPhone().isBlank()
                ? request.receiverPhone().trim()
                : address.getPhone());
        order.setStatus("UNPAID");
        order.setCreatedAt(LocalDateTime.now());

        BigDecimal total = BigDecimal.ZERO;
        List<OrderItem> orderItems = new ArrayList<>();

        for (OrderItemRequest itemRequest : request.orderItems()) {
            if (itemRequest.productId() == null) {
                throw new BusinessException("Product ID không được null");
            }
            if (itemRequest.quantity() == null || itemRequest.quantity() <= 0) {
                throw new BusinessException("Số lượng phải lớn hơn 0");
            }

            Products product = productService.requireProductById(itemRequest.productId());

            Branch fulfillmentBranch = inventoryService.allocateStockForOrder(
                    product,
                    itemRequest.quantity(),
                    isStorePickup,
                    pickupBranch,
                    request.preferredBranchId(),
                    request.preferredCity(),
                    address.getAddress()
            );

            BigDecimal itemTotal = product.getPrice().multiply(BigDecimal.valueOf(itemRequest.quantity()));
            total = total.add(itemTotal);

            OrderItem orderItem = new OrderItem();
            orderItem.setOrder(order);
            orderItem.setProducts(product);
            orderItem.setBranch(fulfillmentBranch);
            orderItem.setQuantity(itemRequest.quantity());
            orderItem.setPrice(product.getPrice());
            orderItems.add(orderItem);
        }

        order.setTotalAmount(total.max(BigDecimal.ZERO));
        order.setOrderItems(orderItems);
        Orders savedOrder = ordersRepository.save(order);

        if (webNotificationService != null && savedOrder != null) {
            String vndAmount = NumberFormat.getIntegerInstance(Locale.of("vi", "VN")).format(savedOrder.getTotalAmount().longValue()) + "₫";
            webNotificationService.notifyAccount(
                    accountId,
                    "ORDER",
                    "Đặt hàng thành công #DH" + savedOrder.getId(),
                    "Đơn hàng #DH" + savedOrder.getId() + " (" + vndAmount + ") đã được khởi tạo và đang chờ thanh toán.",
                    "order.html"
            );
            webNotificationService.notifyAdmins(
                    "ORDER",
                    "Đơn hàng mới #DH" + savedOrder.getId(),
                    "Khách hàng " + savedOrder.getReceiverName() + " vừa tạo đơn hàng #DH" + savedOrder.getId() + " trị giá " + vndAmount + ".",
                    "admin-orders.html"
            );
        }

        List<Long> orderedProductIds = orderItems.stream()
                .map(i -> i.getProducts().getId())
                .distinct()
                .toList();
        if (!orderedProductIds.isEmpty()) {
            cartRepository.deleteByAccountIdAndProductIds(accountId, orderedProductIds);
            for (Long pid : orderedProductIds) {
                try {
                    redisCartService.deleteProduct(accountId, pid);
                } catch (Exception ignored) {
                }
            }
        }
    }

    @Transactional
    @Override
    public void updateOrderAddresses(Long id, Long addressesid) {
        Account account = getCurrentAccount();
        Long accountId = account.getId();
        Orders orders = ordersRepository.findByIdAndUseraddressesAccountId(id, accountId)
                .orElseThrow(() -> new BusinessException("Không tìm thấy đơn hàng"));
        Useraddresses useraddresses = useraddressService.requireOwnedAddress(addressesid, accountId);
        orders.setUseraddresses(useraddresses);
        ordersRepository.save(orders);
    }

    @Transactional(readOnly = true)
    @Override
    public Page<OrdersResponse> getAllOrders(Pageable pageable) {
        Page<Long> idPage = ordersRepository.findAllOrderIds(pageable);
        if (idPage.isEmpty()) {
            return Page.empty(pageable);
        }

        List<Orders> orders = ordersRepository.findAllOrdersWithDetails(idPage.getContent());
        Map<Long, Orders> orderMap = orders.stream()
                .collect(Collectors.toMap(Orders::getId, order -> order));

        return idPage.map(id -> ordersMapper.toResponse(orderMap.get(id)));
    }

    @Transactional(readOnly = true)
    @Override
    public List<OrdersResponse> showOrders() {
        Account account = getCurrentAccount();
        return ordersRepository.findOrdersWithDetailsByAccountId(account.getId()).stream()
                .map(ordersMapper::toResponse)
                .toList();
    }

    @Transactional
    @Override
    public void updateStatus(Long id, String status) {
        if (!"UNPAID".equals(status)
                && !"COMPLETED".equals(status)
                && !"CANCELLED".equals(status)) {
            throw new BusinessException("Trạng thái đơn hàng không hợp lệ");
        }

        Orders orders = ordersRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new BusinessException("Không tìm thấy đơn hàng #" + id));

        String currentStatus = orders.getStatus();
        if (status.equals(currentStatus)) {
            return;
        }

        if ("CANCELLED".equals(currentStatus)) {
            throw new BusinessException("Đơn hàng đã hủy và hoàn kho, không thể chuyển sang trạng thái khác");
        }

        if ("COMPLETED".equals(currentStatus) && "UNPAID".equals(status)) {
            throw new BusinessException("Đơn hàng đã hoàn tất thanh toán, không thể chuyển ngược về Chờ thanh toán");
        }

        if ("CANCELLED".equals(status)) {
            restoreStockForOrder(orders);
        }

        orders.setStatus(status);
        if ("COMPLETED".equals(status) && orders.getPaidAt() == null) {
            orders.setPaidAt(LocalDateTime.now());
        }
        ordersRepository.save(orders);

        if ("COMPLETED".equals(status)) {
            orderNotificationService.sendOrderPaidEmailAsync(orders.getId(), "ADMIN_CONFIRM");
        }

        if (webNotificationService != null && orders.getUseraddresses() != null && orders.getUseraddresses().getAccount() != null) {
            Long ownerId = orders.getUseraddresses().getAccount().getId();
            if ("COMPLETED".equals(status)) {
                webNotificationService.notifyAccount(
                        ownerId,
                        "ORDER",
                        "Đơn hàng #DH" + orders.getId() + " đã hoàn tất",
                        "Đơn hàng #DH" + orders.getId() + " đã xác nhận thanh toán & kích hoạt bảo hành điện tử thành công.",
                        "order.html"
                );
            } else if ("CANCELLED".equals(status)) {
                webNotificationService.notifyAccount(
                        ownerId,
                        "ORDER",
                        "Đơn hàng #DH" + orders.getId() + " đã hủy",
                        "Đơn hàng #DH" + orders.getId() + " đã được hủy và hoàn lại số lượng tồn kho.",
                        "order.html"
                );
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public OrdersResponse searchOrder(Long id) {
        Account account = getCurrentAccount();
        Orders orders = requireOwnedOrderWithDetails(id, account.getId());
        return ordersMapper.toResponse(orders);
    }

    @Transactional
    @Override
    public void cancelledOrder(Long id) {
        Account account = getCurrentAccount();
        Orders orders = requireOwnedOrderWithDetails(id, account.getId());

        if (!"UNPAID".equals(orders.getStatus())) {
            throw new BusinessException("Đơn hàng này không thể hủy ở trạng thái hiện tại");
        }

        restoreStockForOrder(orders);
        orders.setStatus("CANCELLED");
        ordersRepository.save(orders);

        if (webNotificationService != null) {
            webNotificationService.notifyAccount(
                    account.getId(),
                    "ORDER",
                    "Đã hủy đơn hàng #DH" + orders.getId(),
                    "Bạn đã hủy thành công đơn hàng #DH" + orders.getId() + ".",
                    "order.html"
            );
            webNotificationService.notifyAdmins(
                    "ORDER",
                    "Khách hủy đơn #DH" + orders.getId(),
                    "Khách hàng " + orders.getReceiverName() + " vừa hủy đơn hàng #DH" + orders.getId() + ".",
                    "admin-orders.html"
            );
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<Orders> findOrdersWithDetailsByAccount(Long accountId) {
        return ordersRepository.findOrdersWithDetailsByAccountId(accountId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Orders> findOrderForWarrantyLookup(Long orderId, Long accountId, boolean isAdmin) {
        return isAdmin
                ? ordersRepository.findByIdWithDetails(orderId)
                : ordersRepository.findByIdAndAccountIdWithDetails(orderId, accountId);
    }

    @Override
    @Transactional
    public Orders requireOrderForWarrantyClaim(Long orderId, Long accountId) {
        return ordersRepository.findForWarrantyClaimByIdAndAccountId(orderId, accountId)
                .orElseThrow(() -> new BusinessException("Đơn hàng không tồn tại hoặc không thuộc tài khoản của bạn"));
    }

    @Override
    @Transactional(readOnly = true)
    public Orders requireOwnedOrderWithDetails(Long orderId, Long accountId) {
        return ordersRepository.findByIdAndAccountIdWithDetails(orderId, accountId)
                .orElseThrow(() -> new BusinessException("Đơn hàng không tồn tại hoặc không thuộc tài khoản của bạn"));
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportOrdersWorkbook(String status) {
        String normStatus = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status.trim()))
                ? status.trim().toUpperCase(Locale.ROOT)
                : null;

        List<Orders> orders = ordersRepository.findAllWithItemsForDashboard();
        if (normStatus != null) {
            orders = orders.stream()
                    .filter(o -> normStatus.equalsIgnoreCase(o.getStatus()))
                    .toList();
        }

        String[] headers = {
                "Mã đơn", "Người nhận", "Số điện thoại", "Hình thức nhận",
                "Địa chỉ / Cơ sở nhận", "Sản phẩm đặt mua", "Tổng tiền VNĐ",
                "Trạng thái", "Ngày tạo", "Ngày thanh toán"
        };
        int[] widths = {14, 24, 16, 18, 42, 52, 18, 16, 20, 20};
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("DonHang");

            CellStyle headStyle = wb.createCellStyle();
            headStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Font font = wb.createFont();
            font.setBold(true);
            font.setColor(IndexedColors.WHITE.getIndex());
            headStyle.setFont(font);

            Row head = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell c = head.createCell(i);
                c.setCellValue(headers[i]);
                c.setCellStyle(headStyle);
                sheet.setColumnWidth(i, widths[i] * 256);
            }

            int rIdx = 1;
            for (Orders o : orders) {
                Row row = sheet.createRow(rIdx++);
                String fulfillment = "STORE_PICKUP".equalsIgnoreCase(o.getFulfillmentType())
                        ? "Nhận tại cửa hàng"
                        : "Giao tận nơi";
                String dest = "STORE_PICKUP".equalsIgnoreCase(o.getFulfillmentType()) && o.getPickupBranch() != null
                        ? o.getPickupBranch().getName() + " — " + o.getPickupBranch().getAddress()
                        : (o.getUseraddresses() != null ? o.getUseraddresses().getAddress() : "");
                String itemsSummary = o.getOrderItems() == null ? "" : o.getOrderItems().stream()
                        .filter(i -> i.getProducts() != null)
                        .map(i -> i.getProducts().getNameProduct() + " (x" + i.getQuantity() + ")")
                        .collect(Collectors.joining("; "));

                row.createCell(0).setCellValue("DH" + o.getId());
                row.createCell(1).setCellValue(o.getReceiverName() != null ? o.getReceiverName() : "");
                row.createCell(2).setCellValue(o.getReceiverPhone() != null ? o.getReceiverPhone() : "");
                row.createCell(3).setCellValue(fulfillment);
                row.createCell(4).setCellValue(dest != null ? dest : "");
                row.createCell(5).setCellValue(itemsSummary);
                row.createCell(6).setCellValue(o.getTotalAmount() != null ? o.getTotalAmount().doubleValue() : 0);
                row.createCell(7).setCellValue(o.getStatus() != null ? o.getStatus() : "");
                row.createCell(8).setCellValue(o.getCreatedAt() != null ? o.getCreatedAt().format(dtf) : "");
                row.createCell(9).setCellValue(o.getPaidAt() != null ? o.getPaidAt().format(dtf) : "");
            }

            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new BusinessException("Không thể xuất danh sách đơn hàng ra Excel: " + e.getMessage());
        }
    }

    private void restoreStockForOrder(Orders orders) {
        Long fallbackBranchId = orders.getPickupBranch() != null
                ? orders.getPickupBranch().getId()
                : branchService.findFirstBranchId();

        for (OrderItem item : orders.getOrderItems()) {
            Long branchId = item.getBranch() != null ? item.getBranch().getId() : fallbackBranchId;
            inventoryService.restoreStock(item.getProducts().getId(), branchId, item.getQuantity());
        }
    }

    private Account getCurrentAccount() {
        return (Account) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    }
}
