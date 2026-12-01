package com.example.MyProject.ORDER.service.impl;

import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.service.WebNotificationService;
import com.example.MyProject.ORDER.config.SePayConfig;
import com.example.MyProject.ORDER.config.VNPayConfig;
import com.example.MyProject.ORDER.dto.payment.PaymentResponse;
import com.example.MyProject.ORDER.dto.payment.SePayPaymentInfoResponse;
import com.example.MyProject.ORDER.dto.payment.SePayWebhookRequest;
import com.example.MyProject.ORDER.dto.payment.VerifyPaymentRequest;
import com.example.MyProject.ORDER.entity.Orders;
import com.example.MyProject.ORDER.entity.Payment;
import com.example.MyProject.ORDER.mapper.PaymentMapper;
import com.example.MyProject.ORDER.repository.OrdersRepository;
import com.example.MyProject.ORDER.repository.PaymentRepository;
import com.example.MyProject.ORDER.service.OrderNotificationService;
import com.example.MyProject.ORDER.service.PaymentService;
import com.example.MyProject.common.SecurityUtils;
import com.example.MyProject.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
public class PaymentServiceImpl implements PaymentService {

    private final OrdersRepository ordersRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentMapper paymentMapper;
    private final VNPayConfig vnPayConfig;
    private final SePayConfig sePayConfig;
    private final SimpMessagingTemplate messagingTemplate;
    private final OrderNotificationService orderNotificationService;
    private final WebNotificationService webNotificationService;

    @Autowired
    public PaymentServiceImpl(
            OrdersRepository ordersRepository,
            PaymentRepository paymentRepository,
            PaymentMapper paymentMapper,
            VNPayConfig vnPayConfig,
            SePayConfig sePayConfig,
            SimpMessagingTemplate messagingTemplate,
            OrderNotificationService orderNotificationService,
            WebNotificationService webNotificationService
    ) {
        this.ordersRepository = ordersRepository;
        this.paymentRepository = paymentRepository;
        this.paymentMapper = paymentMapper;
        this.vnPayConfig = vnPayConfig;
        this.sePayConfig = sePayConfig;
        this.messagingTemplate = messagingTemplate;
        this.orderNotificationService = orderNotificationService;
        this.webNotificationService = webNotificationService;
    }

    public PaymentServiceImpl(
            OrdersRepository ordersRepository,
            PaymentRepository paymentRepository,
            PaymentMapper paymentMapper,
            VNPayConfig vnPayConfig,
            SePayConfig sePayConfig,
            SimpMessagingTemplate messagingTemplate,
            OrderNotificationService orderNotificationService
    ) {
        this(ordersRepository, paymentRepository, paymentMapper, vnPayConfig, sePayConfig,
                messagingTemplate, orderNotificationService, null);
    }

    @Override
    public String createVNPayPayment(Long orderId, HttpServletRequest request) {
        Account account = SecurityUtils.requireCurrentAccount();

        Orders order = ordersRepository.findByIdAndUseraddressesAccountId(orderId, account.getId())
                .orElseThrow(() -> new BusinessException("Đơn hàng không tồn tại hoặc không thuộc tài khoản của bạn"));
        if (!Objects.equals(account.getId(), order.getUseraddresses().getAccount().getId())) {
            throw new SecurityException("Đơn hàng này không thuộc về tài khoản của bạn");
        }
        if ("COMPLETED".equals(order.getStatus())) {
            throw new BusinessException("Đơn hàng này đã được thanh toán thành công");
        } else if ("CANCELLED".equals(order.getStatus())) {
            throw new BusinessException("Đơn hàng này đã bị hủy");
        }

        long amount = order.getTotalAmount().multiply(new BigDecimal(100)).longValue();

        Map<String, String> vnpParams = new HashMap<>();
        vnpParams.put("vnp_Version", "2.1.0");
        vnpParams.put("vnp_Command", "pay");
        vnpParams.put("vnp_TmnCode", vnPayConfig.getVnpTmnCode());
        vnpParams.put("vnp_Amount", String.valueOf(amount));
        vnpParams.put("vnp_CurrCode", "VND");
        vnpParams.put("vnp_TxnRef", String.valueOf(order.getId()));
        vnpParams.put("vnp_OrderInfo", "Thanh toan don hang " + order.getId());
        vnpParams.put("vnp_OrderType", "other");
        vnpParams.put("vnp_Locale", "vn");
        vnpParams.put("vnp_ReturnUrl", vnPayConfig.getVnpReturnUrl());
        vnpParams.put("vnp_IpAddr", VNPayConfig.getIpAddress(request));

        ZonedDateTime now = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

        vnpParams.put("vnp_CreateDate", now.format(formatter));
        vnpParams.put("vnp_ExpireDate", now.plusMinutes(15).format(formatter));

        List<String> fieldNames = new ArrayList<>(vnpParams.keySet());
        Collections.sort(fieldNames);
        StringBuilder hashData = new StringBuilder();
        StringBuilder query = new StringBuilder();

        Iterator<String> itr = fieldNames.iterator();
        while (itr.hasNext()) {
            String fieldName = itr.next();
            String fieldValue = vnpParams.get(fieldName);
            if (fieldValue != null && !fieldValue.isEmpty()) {
                hashData.append(fieldName).append('=').append(URLEncoder.encode(fieldValue, StandardCharsets.US_ASCII));
                query.append(URLEncoder.encode(fieldName, StandardCharsets.US_ASCII)).append('=').append(URLEncoder.encode(fieldValue, StandardCharsets.US_ASCII));
                if (itr.hasNext()) {
                    query.append('&');
                    hashData.append('&');
                }
            }
        }

        String vnpSecureHash = VNPayConfig.hmacSHA512(vnPayConfig.getSecretKey(), hashData.toString());
        return vnPayConfig.getVnpPayUrl() + "?" + query + "&vnp_SecureHash=" + vnpSecureHash;
    }

    @Transactional
    @Override
    public PaymentResponse processVNPayReturn(Map<String, String> queryParams) {
        return handleVerifiedVnPayParams(queryParams);
    }

    @Transactional
    @Override
    public PaymentResponse verifyAndProcess(VerifyPaymentRequest request) {
        if (request == null || request.getParams() == null) {
            throw new BusinessException("Thiếu thông tin xác thực giao dịch VNPay");
        }
        return handleVerifiedVnPayParams(request.getParams());
    }

    private PaymentResponse handleVerifiedVnPayParams(Map<String, String> params) {
        verifySignature(params);

        String responseCode = params.get("vnp_ResponseCode");
        Long orderId = Long.parseLong(params.get("vnp_TxnRef"));
        BigDecimal amount = new BigDecimal(params.get("vnp_Amount")).divide(new BigDecimal(100));

        boolean isSuccess = "00".equals(responseCode);

        Orders order = ordersRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException("Đơn hàng không tồn tại: " + orderId));

        if (order.getTotalAmount().compareTo(amount) != 0) {
            throw new BusinessException("Số tiền thanh toán không khớp với đơn hàng");
        }

        if (isSuccess && !"COMPLETED".equals(order.getStatus())) {
            order.setStatus("COMPLETED");
            order.setPaidAt(LocalDateTime.now());
            ordersRepository.save(order);
            orderNotificationService.sendOrderPaidEmailAsync(order.getId(), "VNPAY");
            dispatchPaymentSuccessNotifications(order, amount, "VNPay");
        }

        Payment payment = Payment.builder()
                .order(order)
                .transactionId(params.get("vnp_TransactionNo"))
                .paymentGateway("VNPAY")
                .amount(amount)
                .status(isSuccess ? "SUCCESS" : "FAILED")
                .responseCode(responseCode)
                .createdAt(LocalDateTime.now())
                .build();

        return paymentMapper.toResponse(paymentRepository.save(payment));
    }

    @Transactional(readOnly = true)
    @Override
    public SePayPaymentInfoResponse createSePayPayment(Long orderId) {
        Account account = SecurityUtils.requireCurrentAccount();

        Orders order = ordersRepository.findByIdAndUseraddressesAccountId(orderId, account.getId())
                .orElseThrow(() -> new BusinessException("Đơn hàng không tồn tại hoặc không thuộc tài khoản của bạn"));

        if ("COMPLETED".equals(order.getStatus())) {
            throw new BusinessException("Đơn hàng này đã được thanh toán thành công");
        } else if ("CANCELLED".equals(order.getStatus())) {
            throw new BusinessException("Đơn hàng này đã bị hủy");
        }

        String prefix = sePayConfig.getPaymentPrefix() != null && !sePayConfig.getPaymentPrefix().isBlank()
                ? sePayConfig.getPaymentPrefix().trim().toUpperCase()
                : "DH";
        String transferContent = prefix + order.getId();
        long amount = order.getTotalAmount().longValue();

        String qrUrl = String.format(
                "https://qr.sepay.vn/img?acc=%s&bank=%s&amount=%d&des=%s&template=compact",
                URLEncoder.encode(sePayConfig.getAccountNumber(), StandardCharsets.UTF_8),
                URLEncoder.encode(sePayConfig.getBankName(), StandardCharsets.UTF_8),
                amount,
                URLEncoder.encode(transferContent, StandardCharsets.UTF_8)
        );

        return new SePayPaymentInfoResponse(
                order.getId(),
                order.getTotalAmount(),
                sePayConfig.getBankName(),
                sePayConfig.getAccountNumber(),
                sePayConfig.getAccountName(),
                transferContent,
                qrUrl,
                order.getStatus()
        );
    }

    @Transactional
    @Override
    public PaymentResponse processSePayWebhook(SePayWebhookRequest webhookRequest, String authHeader) {
        String expectedApiKey = sePayConfig.getWebhookApiKey();
        if (expectedApiKey == null || expectedApiKey.isBlank()) {
            throw new SecurityException("SePay Webhook API Key chưa được cấu hình trên máy chủ");
        }
        String trimmedKey = expectedApiKey.trim();
        String expectedHeader = "Apikey " + trimmedKey;
        String provided = authHeader != null ? authHeader.trim() : "";
        boolean headerMatch = MessageDigest.isEqual(
                provided.getBytes(StandardCharsets.UTF_8),
                expectedHeader.getBytes(StandardCharsets.UTF_8)
        ) || MessageDigest.isEqual(
                provided.getBytes(StandardCharsets.UTF_8),
                trimmedKey.getBytes(StandardCharsets.UTF_8)
        );
        if (!headerMatch) {
            throw new SecurityException("Invalid SePay Webhook API Key");
        }

        if (webhookRequest == null) {
            throw new IllegalArgumentException("Webhook payload cannot be null");
        }

        if (webhookRequest.transferType() != null && !"in".equalsIgnoreCase(webhookRequest.transferType())) {
            log.info("SePay webhook skipped non-incoming transaction: id={}", webhookRequest.id());
            return null;
        }

        String txId = webhookRequest.id() != null
                ? "SEPAY_" + webhookRequest.id()
                : (webhookRequest.referenceCode() != null ? webhookRequest.referenceCode() : "SEPAY_" + System.currentTimeMillis());

        if (paymentRepository.existsByTransactionId(txId)) {
            Long existingOrderId = extractOrderIdFromContent(webhookRequest.code(), webhookRequest.content());
            if (existingOrderId != null) {
                return paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(existingOrderId)
                        .map(paymentMapper::toResponse)
                        .orElse(null);
            }
            return null;
        }

        Long orderId = extractOrderIdFromContent(webhookRequest.code(), webhookRequest.content());
        if (orderId == null) {
            log.info("SePay webhook skipped transfer without order prefix: txId={}", txId);
            return null;
        }

        Orders order = ordersRepository.findById(orderId).orElse(null);
        if (order == null) {
            log.warn("SePay webhook order not found: orderId={}, txId={}", orderId, txId);
            return null;
        }

        BigDecimal transferAmount = webhookRequest.transferAmount() != null ? webhookRequest.transferAmount() : BigDecimal.ZERO;
        boolean isOrderCancelled = "CANCELLED".equalsIgnoreCase(order.getStatus());
        boolean isAmountEnough = transferAmount.compareTo(order.getTotalAmount()) >= 0;
        boolean canComplete = !isOrderCancelled && isAmountEnough;

        if (canComplete && !"COMPLETED".equals(order.getStatus())) {
            order.setStatus("COMPLETED");
            order.setPaidAt(LocalDateTime.now());
            ordersRepository.save(order);
            orderNotificationService.sendOrderPaidEmailAsync(order.getId(), "SEPAY");
            dispatchPaymentSuccessNotifications(order, transferAmount, "SePay VietQR");
        }

        String responseCode = isOrderCancelled
                ? "ORDER_CANCELLED"
                : (isAmountEnough ? "00" : "AMOUNT_MISMATCH");

        Payment payment = Payment.builder()
                .order(order)
                .transactionId(txId)
                .paymentGateway("SEPAY")
                .amount(transferAmount)
                .status(canComplete ? "SUCCESS" : "FAILED")
                .responseCode(responseCode)
                .createdAt(LocalDateTime.now())
                .build();

        Payment savedPayment = paymentRepository.save(payment);
        PaymentResponse response = paymentMapper.toResponse(savedPayment);

        try {
            Object signalPayload = Map.of(
                    "event", "PAYMENT_UPDATED",
                    "orderId", order.getId(),
                    "status", savedPayment.getStatus()
            );
            messagingTemplate.convertAndSend("/topic/payment/" + order.getId(), signalPayload);
        } catch (Exception ignored) {
        }

        return response;
    }

    private Long extractOrderIdFromContent(String code, String content) {
        String prefix = sePayConfig.getPaymentPrefix() != null && !sePayConfig.getPaymentPrefix().isBlank()
                ? sePayConfig.getPaymentPrefix().trim()
                : "DH";
        Pattern pattern = Pattern.compile(Pattern.quote(prefix) + "\\s*(\\d+)", Pattern.CASE_INSENSITIVE);

        if (code != null && !code.isBlank()) {
            Matcher m = pattern.matcher(code);
            if (m.find()) {
                return Long.parseLong(m.group(1));
            }
        }
        if (content != null && !content.isBlank()) {
            Matcher m = pattern.matcher(content);
            if (m.find()) {
                return Long.parseLong(m.group(1));
            }
        }
        return null;
    }

    @Transactional(readOnly = true)
    @Override
    public Page<PaymentResponse> getPaymentsByOrderId(Pageable pageable) {
        return paymentRepository.findAll(pageable).map(paymentMapper::toResponse);
    }

    @Transactional(readOnly = true)
    @Override
    public PaymentResponse getLatestPaymentByOrderId(Long orderId) {
        Account account = SecurityUtils.requireCurrentAccount();
        if (!"ADMIN".equalsIgnoreCase(account.getRole()) && !"ROLE_ADMIN".equalsIgnoreCase(account.getRole())) {
            ordersRepository.findByIdAndUseraddressesAccountId(orderId, account.getId())
                    .orElseThrow(() -> new BusinessException("Đơn hàng không tồn tại hoặc không thuộc tài khoản của bạn"));
        }
        return paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                .map(paymentMapper::toResponse)
                .orElseThrow(() -> new BusinessException("Chưa có thông tin giao dịch cho đơn hàng này"));
    }

    private void verifySignature(Map<String, String> queryParams) {
        Map<String, String> fields = new HashMap<>(queryParams);
        String vnpSecureHash = fields.remove("vnp_SecureHash");
        fields.remove("vnp_SecureHashType");

        List<String> fieldNames = new ArrayList<>(fields.keySet());
        Collections.sort(fieldNames);
        StringBuilder hashData = new StringBuilder();
        Iterator<String> itr = fieldNames.iterator();
        while (itr.hasNext()) {
            String fieldName = itr.next();
            String fieldValue = fields.get(fieldName);
            if (fieldValue != null && !fieldValue.isEmpty()) {
                hashData.append(fieldName).append('=').append(URLEncoder.encode(fieldValue, StandardCharsets.US_ASCII));
                if (itr.hasNext()) {
                    hashData.append('&');
                }
            }
        }

        String signValue = VNPayConfig.hmacSHA512(vnPayConfig.getSecretKey(), hashData.toString());
        if (!signValue.equalsIgnoreCase(vnpSecureHash)) {
            throw new IllegalArgumentException("Invalid Checksum");
        }
    }

    private void dispatchPaymentSuccessNotifications(Orders order, BigDecimal paidAmount, String gatewayLabel) {
        if (webNotificationService == null || order == null) return;
        try {
            String vndAmount = NumberFormat.getIntegerInstance(Locale.of("vi", "VN")).format(paidAmount.longValue()) + "₫";
            Long ownerId = (order.getUseraddresses() != null && order.getUseraddresses().getAccount() != null)
                    ? order.getUseraddresses().getAccount().getId()
                    : null;
            if (ownerId != null) {
                webNotificationService.notifyAccount(
                        ownerId,
                        "PAYMENT",
                        "Thanh toán thành công #DH" + order.getId(),
                        "Đã xác nhận thanh toán " + vndAmount + " qua " + gatewayLabel + ". Bảo hành điện tử đã tự động kích hoạt.",
                        "order.html"
                );
            }
            webNotificationService.notifyAdmins(
                    "PAYMENT",
                    "Nhận thanh toán #DH" + order.getId(),
                    "Đơn hàng #DH" + order.getId() + " vừa thanh toán thành công " + vndAmount + " qua " + gatewayLabel + ".",
                    "admin-payment.html"
            );
        } catch (Exception e) {
            log.warn("Could not dispatch web payment notification for order #{}: {}", order.getId(), e.getMessage());
        }
    }
}
