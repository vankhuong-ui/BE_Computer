package com.example.MyProject.ORDER.service;

import com.example.MyProject.ORDER.entity.OrderItem;
import com.example.MyProject.ORDER.entity.Orders;
import com.example.MyProject.ORDER.repository.OrdersRepository;
import com.example.MyProject.common.BrevoEmailClient;
import com.example.MyProject.common.StoreConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * Sends asynchronous order creation receipt and payment/electronic-warranty confirmation emails via BrevoEmailClient.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderNotificationService {

    private final OrdersRepository ordersRepository;
    private final BrevoEmailClient brevoEmailClient;

    @Value("${orders.notification.email-enabled:true}")
    private boolean emailEnabled = true;

    @Value("${app.frontend-url:https://hk-computer.vercel.app}")
    private String frontendUrl = "https://hk-computer.vercel.app";

    @Async
    public void sendOrderCreatedEmailAsync(Long orderId) {
        if (!emailEnabled || orderId == null) {
            return;
        }
        if (!brevoEmailClient.isConfigured()) {
            log.info("Skip order-created email for #DH{}: Brevo is not configured", orderId);
            return;
        }

        try {
            Orders order = ordersRepository.findByIdWithDetails(orderId).orElse(null);
            if (order == null || order.getUseraddresses() == null || order.getUseraddresses().getAccount() == null) {
                return;
            }
            String toEmail = order.getUseraddresses().getAccount().getGmail();
            if (toEmail == null || toEmail.isBlank()) {
                return;
            }

            NumberFormat vnd = NumberFormat.getIntegerInstance(Locale.of("vi", "VN"));
            String receiver = (order.getReceiverName() != null && !order.getReceiverName().isBlank())
                    ? order.getReceiverName().trim()
                    : "Quý khách";
            String fulfillmentLabel = "STORE_PICKUP".equalsIgnoreCase(order.getFulfillmentType())
                    ? "Nhận trực tiếp tại " + StoreConstants.STORE_FULL_LABEL
                    : "Giao hàng tận nơi";

            StringBuilder body = new StringBuilder();
            body.append("Xin chào ").append(receiver).append(",\n\n")
                    .append("HK COMPUTER đã tiếp nhận đơn hàng #DH").append(order.getId()).append(" của bạn.\n")
                    .append("Hình thức nhận hàng: ").append(fulfillmentLabel).append("\n\n")
                    .append("CHI TIẾT ĐƠN HÀNG:\n");

            if (order.getOrderItems() != null) {
                for (OrderItem item : order.getOrderItems()) {
                    if (item.getProducts() == null) continue;
                    int qty = item.getQuantity() != null ? item.getQuantity() : 1;
                    body.append("- ").append(item.getProducts().getNameProduct())
                            .append(" x").append(qty)
                            .append(" | Đơn giá: ").append(vnd.format(item.getPrice().longValue())).append("đ\n");
                }
            }

            String baseUrl = frontendUrl.replaceAll("/$", "");
            body.append("\nTổng thanh toán: ")
                    .append(vnd.format(order.getTotalAmount().longValue())).append("đ\n")
                    .append("Theo dõi và thanh toán đơn hàng tại: ").append(baseUrl).append("/don-hang\n")
                    .append("Hotline hỗ trợ: ").append(StoreConstants.STORE_HOTLINE).append("\n\n")
                    .append("Trân trọng,\nĐội ngũ HK COMPUTER");

            brevoEmailClient.sendTextEmail(
                    toEmail,
                    "[HK COMPUTER] Xác nhận tiếp nhận đơn hàng #DH" + order.getId(),
                    body.toString()
            );
            log.info("Sent order-created confirmation email for #DH{}", orderId);
        } catch (Exception e) {
            log.warn("Could not send order-created email for order #{}: {}", orderId, e.getMessage());
        }
    }

    @Async
    public void sendOrderPaidEmailAsync(Long orderId, String gateway) {
        if (!emailEnabled || orderId == null) {
            return;
        }
        if (!brevoEmailClient.isConfigured()) {
            log.info("Skip order-paid email for #DH{}: Brevo is not configured", orderId);
            return;
        }

        try {
            Orders order = ordersRepository.findByIdWithDetails(orderId).orElse(null);
            if (order == null || order.getUseraddresses() == null || order.getUseraddresses().getAccount() == null) {
                return;
            }
            String toEmail = order.getUseraddresses().getAccount().getGmail();
            if (toEmail == null || toEmail.isBlank()) {
                return;
            }

            NumberFormat vnd = NumberFormat.getIntegerInstance(Locale.of("vi", "VN"));
            String receiver = (order.getReceiverName() != null && !order.getReceiverName().isBlank())
                    ? order.getReceiverName().trim()
                    : "Quý khách";
            String gatewayLabel = formatGatewayLabel(gateway);

            StringBuilder body = new StringBuilder();
            body.append("Xin chào ").append(receiver).append(",\n\n")
                    .append("Cảm ơn bạn đã mua sắm tại HK COMPUTER! Đơn hàng #DH").append(order.getId())
                    .append(" của bạn đã thanh toán thành công (").append(gatewayLabel).append(").\n\n")
                    .append("CHI TIẾT ĐƠN HÀNG & MÃ BẢO HÀNH ĐIỆN TỬ:\n");

            if (order.getOrderItems() != null) {
                for (OrderItem item : order.getOrderItems()) {
                    if (item.getProducts() == null) continue;
                    int qty = Math.max(1, item.getQuantity() != null ? item.getQuantity() : 1);
                    String serialRange = buildWarrantySerialRange(order.getId(), item.getProducts().getId(), qty);
                    body.append("- ").append(item.getProducts().getNameProduct())
                            .append(" x").append(qty)
                            .append(" | Đơn giá: ").append(vnd.format(item.getPrice().longValue())).append("đ")
                            .append(" | Serial BH: ").append(serialRange).append("\n");
                }
            }

            String baseUrl = frontendUrl.replaceAll("/$", "");
            body.append("\nTổng thanh toán: ")
                    .append(vnd.format(order.getTotalAmount().longValue())).append("đ\n")
                    .append("Tra cứu bảo hành điện tử trực tuyến tại: ").append(baseUrl).append("/bao-hanh\n")
                    .append("Xem lịch sử đơn hàng tại: ").append(baseUrl).append("/don-hang\n\n")
                    .append("Trân trọng,\nĐội ngũ HK COMPUTER");

            brevoEmailClient.sendTextEmail(
                    toEmail,
                    "[HK COMPUTER] Xác nhận thanh toán & Kích hoạt bảo hành đơn #DH" + order.getId(),
                    body.toString()
            );
            log.info("Sent order-paid confirmation email for #DH{} via {}", orderId, gatewayLabel);
        } catch (Exception e) {
            log.warn("Could not send order confirmation email for order #{}: {}", orderId, e.getMessage());
        }
    }

    static String buildWarrantySerialRange(Long orderId, Long productId, int quantity) {
        String first = "BH-" + orderId + "-" + productId + "-1";
        if (quantity <= 1) {
            return first;
        }
        String last = "BH-" + orderId + "-" + productId + "-" + quantity;
        return first + " đến " + last;
    }

    private String formatGatewayLabel(String gateway) {
        if (gateway == null || gateway.isBlank()) {
            return "Thanh toán thành công";
        }
        return switch (gateway.trim().toUpperCase(Locale.ROOT)) {
            case "SEPAY" -> "Chuyển khoản VietQR (SePay)";
            case "VNPAY" -> "Cổng thanh toán VNPay";
            case "ADMIN_CONFIRM" -> "Xác nhận thanh toán trực tiếp / COD";
            default -> gateway.trim();
        };
    }
}
