package com.example.MyProject.ORDER.service;

import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.AUTH.entity.Useraddresses;
import com.example.MyProject.AUTH.service.UseraddressService;
import com.example.MyProject.ORDER.config.SePayConfig;
import com.example.MyProject.ORDER.config.VNPayConfig;
import com.example.MyProject.ORDER.dto.orderItem.OrderItemRequest;
import com.example.MyProject.ORDER.dto.orders.OrdersRequest;
import com.example.MyProject.ORDER.dto.payment.PaymentResponse;
import com.example.MyProject.ORDER.dto.payment.SePayWebhookRequest;
import com.example.MyProject.ORDER.dto.payment.VerifyPaymentRequest;
import com.example.MyProject.ORDER.entity.OrderItem;
import com.example.MyProject.ORDER.entity.Orders;
import com.example.MyProject.ORDER.entity.Payment;
import com.example.MyProject.ORDER.mapper.OrdersMapper;
import com.example.MyProject.ORDER.mapper.PaymentMapper;
import com.example.MyProject.ORDER.repository.CartRepository;
import com.example.MyProject.ORDER.repository.OrdersRepository;
import com.example.MyProject.ORDER.repository.PaymentRepository;
import com.example.MyProject.ORDER.service.impl.OrdersServiceImpl;
import com.example.MyProject.ORDER.service.impl.PaymentServiceImpl;
import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.PRODUCT.service.InventoryService;
import com.example.MyProject.PRODUCT.service.ProductService;
import com.example.MyProject.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderPaymentFlowTest {

    @Mock private OrdersMapper ordersMapper;
    @Mock private OrdersRepository ordersRepository;
    @Mock private CartRepository cartRepository;
    @Mock private RedisCartService redisCartService;
    @Mock private OrderNotificationService orderNotificationService;
    @Mock private UseraddressService useraddressService;
    @Mock private ProductService productService;
    @Mock private InventoryService inventoryService;

    @Mock private PaymentRepository paymentRepository;
    @Mock private PaymentMapper paymentMapper;
    @Mock private SimpMessagingTemplate messagingTemplate;

    private OrdersServiceImpl ordersService;
    private PaymentServiceImpl paymentService;
    private VNPayConfig vnPayConfig;
    private SePayConfig sePayConfig;

    @BeforeEach
    void setUp() {
        ordersService = new OrdersServiceImpl(
                ordersMapper, ordersRepository, cartRepository, redisCartService,
                orderNotificationService, useraddressService, productService, inventoryService
        );

        vnPayConfig = new VNPayConfig();
        ReflectionTestUtils.setField(vnPayConfig, "vnpPayUrl", "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html");
        ReflectionTestUtils.setField(vnPayConfig, "vnpReturnUrl", "http://localhost:5500/payment-result.html");
        ReflectionTestUtils.setField(vnPayConfig, "vnpTmnCode", "TESTCODE");
        ReflectionTestUtils.setField(vnPayConfig, "secretKey", "MY_VNPAY_TEST_SECRET_KEY_123456");

        sePayConfig = new SePayConfig();
        ReflectionTestUtils.setField(sePayConfig, "bankName", "MBBank");
        ReflectionTestUtils.setField(sePayConfig, "accountNumber", "0987654321");
        ReflectionTestUtils.setField(sePayConfig, "accountName", "HK COMPUTER");
        ReflectionTestUtils.setField(sePayConfig, "webhookApiKey", "sepay_secret_999");
        ReflectionTestUtils.setField(sePayConfig, "paymentPrefix", "DH");

        paymentService = new PaymentServiceImpl(
                ordersRepository, paymentRepository, paymentMapper,
                vnPayConfig, sePayConfig, messagingTemplate, orderNotificationService
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createHomeDeliveryOrderAllocatesBranchStockCalculatesTotalAndCleansCart() {
        Account customer = authenticateCustomer(7L);

        Useraddresses address = new Useraddresses();
        address.setId(21L);
        address.setUsername("Lê Văn Khách");
        address.setPhone("0912345678");
        address.setAddress("123 Thái Hà, Hà Nội");

        Products dell7490 = new Products();
        dell7490.setId(5L);
        dell7490.setNameProduct("Laptop Dell Latitude 7490");
        dell7490.setPrice(new BigDecimal("6990000"));

        when(useraddressService.resolveAddressForOrder(eq(customer), eq(21L), eq(false), any(), any(), isNull()))
                .thenReturn(address);
        when(productService.requireProductById(5L)).thenReturn(dell7490);

        OrdersRequest req = new OrdersRequest(
                21L,
                "HOME_DELIVERY",
                "Lê Văn Khách",
                "0912345678",
                List.of(new OrderItemRequest(5L, 2))
        );

        ordersService.createOrser(req);

        ArgumentCaptor<Orders> savedCaptor = ArgumentCaptor.forClass(Orders.class);
        verify(ordersRepository).save(savedCaptor.capture());
        Orders savedOrder = savedCaptor.getValue();
        assertThat(savedOrder.getStatus()).isEqualTo("UNPAID");
        assertThat(savedOrder.getTotalAmount()).isEqualByComparingTo("13980000");
        assertThat(savedOrder.getOrderItems()).hasSize(1);
        verify(inventoryService).allocateStockForOrder(dell7490, 2);

        verify(cartRepository).deleteByAccountIdAndProductIds(7L, List.of(5L));
        verify(redisCartService).deleteProduct(7L, 5L);
    }

    @Test
    void cancellingUnpaidOrderRestoresStockAndBlocksCancellingPaidOrder() {
        authenticateCustomer(7L);

        Products laptop = new Products();
        laptop.setId(5L);

        OrderItem item = new OrderItem();
        item.setProducts(laptop);
        item.setQuantity(3);

        Orders unpaid = new Orders();
        unpaid.setId(88L);
        unpaid.setStatus("UNPAID");
        unpaid.setOrderItems(List.of(item));

        when(ordersRepository.findByIdAndAccountIdForUpdate(88L, 7L)).thenReturn(Optional.of(unpaid));

        ordersService.cancelledOrder(88L);

        verify(inventoryService).restoreStock(5L, 3);
        assertThat(unpaid.getStatus()).isEqualTo("CANCELLED");

        Orders completed = new Orders();
        completed.setId(89L);
        completed.setStatus("COMPLETED");
        when(ordersRepository.findByIdAndAccountIdForUpdate(89L, 7L)).thenReturn(Optional.of(completed));

        assertThatThrownBy(() -> ordersService.cancelledOrder(89L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("không thể hủy");
    }

    @Test
    void sePayWebhookValidatesApiKeyCompletesOrderPushesWebSocketAndTriggersEmail() {
        Orders order = new Orders();
        order.setId(55L);
        order.setStatus("UNPAID");
        order.setTotalAmount(new BigDecimal("8490000"));

        SePayWebhookRequest payload = new SePayWebhookRequest(
                9001L,
                "MBBank",
                "2026-11-27 21:00:00",
                "0987654321",
                "DH55",
                "Chuyen khoan don hang DH55",
                "in",
                new BigDecimal("8490000"),
                new BigDecimal("50000000"),
                null,
                "FT26331",
                ""
        );

        assertThatThrownBy(() -> paymentService.processSePayWebhook(payload, "Apikey wrong_key"))
                .isInstanceOf(SecurityException.class);

        when(ordersRepository.findByIdForUpdate(55L)).thenReturn(Optional.of(order));
        when(paymentRepository.findFirstByPaymentGatewayAndTransactionIdOrderByCreatedAtDesc("SEPAY", "SEPAY_9001"))
                .thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentMapper.toResponse(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            return new PaymentResponse(1L, 55L, p.getTransactionId(), p.getPaymentGateway(), p.getAmount(), p.getStatus(), p.getResponseCode(), p.getCreatedAt());
        });

        PaymentResponse resp = paymentService.processSePayWebhook(payload, "Apikey sepay_secret_999");

        assertThat(resp).isNotNull();
        assertThat(resp.status()).isEqualTo("SUCCESS");
        assertThat(resp.responseCode()).isEqualTo("00");
        assertThat(order.getStatus()).isEqualTo("COMPLETED");
        assertThat(order.getPaidAt()).isNotNull();
        Object expectedWsSignal = Map.of(
                "event", "PAYMENT_UPDATED",
                "orderId", 55L,
                "status", "SUCCESS"
        );
        verify(messagingTemplate).convertAndSend("/topic/payment/55", expectedWsSignal);
        verify(orderNotificationService).sendOrderPaidEmailAsync(55L, "SEPAY");
    }

    @Test
    void vnPayVerificationRejectsTamperedSignatureAndCompletesValidSignedCallback() {
        Orders order = new Orders();
        order.setId(77L);
        order.setStatus("UNPAID");
        order.setTotalAmount(new BigDecimal("6990000"));

        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Amount", "699000000");
        params.put("vnp_ResponseCode", "00");
        params.put("vnp_TransactionStatus", "00");
        params.put("vnp_TransactionNo", "14558899");
        params.put("vnp_TxnRef", "77");

        Map<String, String> tampered = new HashMap<>(params);
        tampered.put("vnp_SecureHash", "deadbeef");
        VerifyPaymentRequest badReq = new VerifyPaymentRequest();
        badReq.setParams(tampered);

        assertThatThrownBy(() -> paymentService.verifyAndProcess(badReq))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid Checksum");

        Map<String, String> signed = signVnPayParams(params);
        VerifyPaymentRequest goodReq = new VerifyPaymentRequest();
        goodReq.setParams(signed);

        when(ordersRepository.findByIdForUpdate(77L)).thenReturn(Optional.of(order));
        when(paymentRepository.findFirstByPaymentGatewayAndTransactionIdOrderByCreatedAtDesc("VNPAY", "14558899"))
                .thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentMapper.toResponse(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            return new PaymentResponse(2L, 77L, p.getTransactionId(), p.getPaymentGateway(), p.getAmount(), p.getStatus(), p.getResponseCode(), p.getCreatedAt());
        });

        PaymentResponse verified = paymentService.verifyAndProcess(goodReq);
        assertThat(verified.status()).isEqualTo("SUCCESS");
        assertThat(order.getStatus()).isEqualTo("COMPLETED");
        verify(orderNotificationService).sendOrderPaidEmailAsync(77L, "VNPAY");
    }

    @Test
    void vnPayCancelledOrderNeverTransitionsToCompletedAndLogsOrderCancelledForRefund() {
        Orders cancelled = new Orders();
        cancelled.setId(91L);
        cancelled.setStatus("CANCELLED");
        cancelled.setTotalAmount(new BigDecimal("6990000"));

        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Amount", "699000000");
        params.put("vnp_ResponseCode", "00");
        params.put("vnp_TransactionStatus", "00");
        params.put("vnp_TransactionNo", "14559901");
        params.put("vnp_TxnRef", "91");
        Map<String, String> signed = signVnPayParams(params);

        when(ordersRepository.findByIdForUpdate(91L)).thenReturn(Optional.of(cancelled));
        when(paymentRepository.findFirstByPaymentGatewayAndTransactionIdOrderByCreatedAtDesc("VNPAY", "14559901"))
                .thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentMapper.toResponse(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            return new PaymentResponse(3L, 91L, p.getTransactionId(), p.getPaymentGateway(), p.getAmount(), p.getStatus(), p.getResponseCode(), p.getCreatedAt());
        });

        VerifyPaymentRequest req = new VerifyPaymentRequest();
        req.setParams(signed);
        PaymentResponse resp = paymentService.verifyAndProcess(req);

        assertThat(cancelled.getStatus()).isEqualTo("CANCELLED");
        assertThat(resp.status()).isEqualTo("FAILED");
        assertThat(resp.responseCode()).isEqualTo("ORDER_CANCELLED");
        verify(orderNotificationService, never()).sendOrderPaidEmailAsync(anyLong(), anyString());
    }

    @Test
    void vnPayVerifyHandlesInvalidChecksumWrongAmountAndReplayIdempotency() {
        Orders order = new Orders();
        order.setId(105L);
        order.setStatus("UNPAID");
        order.setTotalAmount(new BigDecimal("5000000"));

        Map<String, String> baseParams = new TreeMap<>();
        baseParams.put("vnp_Amount", "500000000");
        baseParams.put("vnp_ResponseCode", "00");
        baseParams.put("vnp_TransactionStatus", "00");
        baseParams.put("vnp_TransactionNo", "22334455");
        baseParams.put("vnp_TxnRef", "105");

        // 1. Invalid signature is rejected
        Map<String, String> badChecksum = new HashMap<>(baseParams);
        badChecksum.put("vnp_SecureHash", "bad_sig");
        VerifyPaymentRequest badRequest = new VerifyPaymentRequest();
        badRequest.setParams(badChecksum);
        assertThatThrownBy(() -> paymentService.verifyAndProcess(badRequest))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid Checksum");

        // 2. Wrong amount is rejected without completing the order
        Map<String, String> wrongAmount = new TreeMap<>(baseParams);
        wrongAmount.put("vnp_Amount", "100000000");
        when(ordersRepository.findByIdForUpdate(105L)).thenReturn(Optional.of(order));
        VerifyPaymentRequest wrongAmountRequest = new VerifyPaymentRequest();
        wrongAmountRequest.setParams(signVnPayParams(wrongAmount));
        assertThatThrownBy(() -> paymentService.verifyAndProcess(wrongAmountRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("không khớp");
        assertThat(order.getStatus()).isEqualTo("UNPAID");

        // 3. Valid IPN -> 00, completes order, saves 1 Payment
        List<Payment> savedPayments = new ArrayList<>();
        when(paymentRepository.findFirstByPaymentGatewayAndTransactionIdOrderByCreatedAtDesc("VNPAY", "22334455"))
                .thenAnswer(inv -> savedPayments.stream().findFirst());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            savedPayments.add(p);
            return p;
        });
        when(paymentMapper.toResponse(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            return new PaymentResponse(10L, 105L, p.getTransactionId(), p.getPaymentGateway(), p.getAmount(), p.getStatus(), p.getResponseCode(), p.getCreatedAt());
        });

        Map<String, String> signedValid = signVnPayParams(baseParams);
        VerifyPaymentRequest validRequest = new VerifyPaymentRequest();
        validRequest.setParams(signedValid);
        assertThat(paymentService.verifyAndProcess(validRequest).status()).isEqualTo("SUCCESS");
        assertThat(order.getStatus()).isEqualTo("COMPLETED");
        assertThat(savedPayments).hasSize(1);

        // 4. Re-verifying the same gateway transaction does not duplicate payment or email
        assertThat(paymentService.verifyAndProcess(validRequest).status()).isEqualTo("SUCCESS");
        assertThat(savedPayments).hasSize(1);
        verify(orderNotificationService, times(1)).sendOrderPaidEmailAsync(105L, "VNPAY");
    }

    @Test
    void vnPayVerifyReturnsExistingPaymentForSameTransactionOnCompletedOrder() {
        Orders completedOrder = new Orders();
        completedOrder.setId(201L);
        completedOrder.setStatus("COMPLETED");
        completedOrder.setTotalAmount(new BigDecimal("5000000"));

        Payment existingPayment = Payment.builder()
                .order(completedOrder)
                .transactionId("VNPAY-201")
                .paymentGateway("VNPAY")
                .amount(new BigDecimal("5000000"))
                .status("SUCCESS")
                .responseCode("00")
                .build();
        PaymentResponse expectedResponse = new PaymentResponse(
                51L, 201L, "VNPAY-201", "VNPAY", new BigDecimal("5000000"),
                "SUCCESS", "00", null
        );

        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Amount", "500000000");
        params.put("vnp_ResponseCode", "00");
        params.put("vnp_TransactionStatus", "00");
        params.put("vnp_TransactionNo", "VNPAY-201");
        params.put("vnp_TxnRef", "201");
        VerifyPaymentRequest request = new VerifyPaymentRequest();
        request.setParams(signVnPayParams(params));

        when(ordersRepository.findByIdForUpdate(201L)).thenReturn(Optional.of(completedOrder));
        when(paymentRepository.findFirstByPaymentGatewayAndTransactionIdOrderByCreatedAtDesc("VNPAY", "VNPAY-201"))
                .thenReturn(Optional.of(existingPayment));
        when(paymentMapper.toResponse(existingPayment)).thenReturn(expectedResponse);

        PaymentResponse response = paymentService.verifyAndProcess(request);

        assertThat(response).isSameAs(expectedResponse);
        verify(paymentRepository, never()).save(any(Payment.class));
        verify(orderNotificationService, never()).sendOrderPaidEmailAsync(anyLong(), anyString());
        verify(messagingTemplate, never()).convertAndSend(anyString(), any(Object.class));
    }

    @Test
    void vnPayVerifyRecordsDifferentSuccessfulTransactionAsDuplicateWithoutChangingOrder() {
        LocalDateTime paidAt = LocalDateTime.of(2026, 12, 30, 10, 15);
        Orders completedOrder = new Orders();
        completedOrder.setId(202L);
        completedOrder.setStatus("COMPLETED");
        completedOrder.setPaidAt(paidAt);
        completedOrder.setTotalAmount(new BigDecimal("5000000"));

        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Amount", "500000000");
        params.put("vnp_ResponseCode", "00");
        params.put("vnp_TransactionStatus", "00");
        params.put("vnp_TransactionNo", "VNPAY-202-SECOND");
        params.put("vnp_TxnRef", "202");
        VerifyPaymentRequest request = new VerifyPaymentRequest();
        request.setParams(signVnPayParams(params));

        when(ordersRepository.findByIdForUpdate(202L)).thenReturn(Optional.of(completedOrder));
        when(paymentRepository.findFirstByPaymentGatewayAndTransactionIdOrderByCreatedAtDesc("VNPAY", "VNPAY-202-SECOND"))
                .thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(paymentMapper.toResponse(any(Payment.class))).thenAnswer(invocation -> {
            Payment payment = invocation.getArgument(0);
            return new PaymentResponse(
                    52L, 202L, payment.getTransactionId(), payment.getPaymentGateway(), payment.getAmount(),
                    payment.getStatus(), payment.getResponseCode(), payment.getCreatedAt()
            );
        });

        PaymentResponse response = paymentService.verifyAndProcess(request);

        ArgumentCaptor<Payment> paymentCaptor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(paymentCaptor.capture());
        Payment duplicatePayment = paymentCaptor.getValue();
        assertThat(duplicatePayment.getStatus()).isEqualTo("SUCCESS");
        assertThat(duplicatePayment.getResponseCode()).isEqualTo("DUPLICATE_PAYMENT");
        assertThat(duplicatePayment.getTransactionId()).isEqualTo("VNPAY-202-SECOND");
        assertThat(response.status()).isEqualTo("SUCCESS");
        assertThat(response.responseCode()).isEqualTo("DUPLICATE_PAYMENT");
        assertThat(completedOrder.getStatus()).isEqualTo("COMPLETED");
        assertThat(completedOrder.getPaidAt()).isEqualTo(paidAt);
        verify(ordersRepository, never()).save(completedOrder);
        verify(orderNotificationService, never()).sendOrderPaidEmailAsync(anyLong(), anyString());
        verify(messagingTemplate, never()).convertAndSend(anyString(), any(Object.class));
    }

    @Test
    void vnPayRequiresBothResponseCodeAndTransactionStatusToBe00() {
        Orders order = new Orders();
        order.setId(108L);
        order.setStatus("UNPAID");
        order.setTotalAmount(new BigDecimal("3000000"));

        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Amount", "300000000");
        params.put("vnp_ResponseCode", "00");
        params.put("vnp_TransactionStatus", "02");
        params.put("vnp_TransactionNo", "33445566");
        params.put("vnp_TxnRef", "108");

        when(ordersRepository.findByIdForUpdate(108L)).thenReturn(Optional.of(order));
        when(paymentRepository.findFirstByPaymentGatewayAndTransactionIdOrderByCreatedAtDesc("VNPAY", "33445566"))
                .thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentMapper.toResponse(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            return new PaymentResponse(11L, 108L, p.getTransactionId(), p.getPaymentGateway(), p.getAmount(), p.getStatus(), p.getResponseCode(), p.getCreatedAt());
        });

        VerifyPaymentRequest req = new VerifyPaymentRequest();
        req.setParams(signVnPayParams(params));
        PaymentResponse resp = paymentService.verifyAndProcess(req);

        assertThat(order.getStatus()).isEqualTo("UNPAID");
        assertThat(resp.status()).isEqualTo("FAILED");
        verify(orderNotificationService, never()).sendOrderPaidEmailAsync(anyLong(), anyString());
    }

    @Test
    void twoConcurrentSePayWebhooksWithSameTransactionCreateOnlyOnePaymentAndSendEmailOnce() throws Exception {
        Orders order = new Orders();
        order.setId(200L);
        order.setStatus("UNPAID");
        order.setTotalAmount(new BigDecimal("4500000"));

        ReentrantLock simulatedRowLock = new ReentrantLock();
        List<Payment> storedPayments = new ArrayList<>();
        AtomicInteger emailCount = new AtomicInteger();

        when(ordersRepository.findByIdForUpdate(200L)).thenAnswer(inv -> {
            simulatedRowLock.lock();
            return Optional.of(order);
        });
        when(paymentRepository.findFirstByPaymentGatewayAndTransactionIdOrderByCreatedAtDesc("SEPAY", "SEPAY_7777"))
                .thenAnswer(inv -> storedPayments.stream().findFirst());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            storedPayments.add(p);
            return p;
        });
        when(paymentMapper.toResponse(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            return new PaymentResponse(20L, 200L, p.getTransactionId(), p.getPaymentGateway(), p.getAmount(), p.getStatus(), p.getResponseCode(), p.getCreatedAt());
        });
        doAnswer(inv -> {
            emailCount.incrementAndGet();
            return null;
        }).when(orderNotificationService).sendOrderPaidEmailAsync(200L, "SEPAY");

        SePayWebhookRequest payload = new SePayWebhookRequest(
                7777L, "MBBank", "2027-01-01 18:00:00", "0987654321",
                "DH200", "Chuyen khoan DH200", "in", new BigDecimal("4500000"),
                new BigDecimal("50000000"), null, "FT999", ""
        );

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch startGate = new CountDownLatch(1);
        Callable<PaymentResponse> task = () -> {
            startGate.await();
            try {
                return paymentService.processSePayWebhook(payload, "Apikey sepay_secret_999");
            } finally {
                if (simulatedRowLock.isHeldByCurrentThread()) {
                    simulatedRowLock.unlock();
                }
            }
        };

        Future<PaymentResponse> f1 = pool.submit(task);
        Future<PaymentResponse> f2 = pool.submit(task);
        startGate.countDown();

        PaymentResponse r1 = f1.get(5, TimeUnit.SECONDS);
        PaymentResponse r2 = f2.get(5, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(r1.status()).isEqualTo("SUCCESS");
        assertThat(r2.status()).isEqualTo("SUCCESS");
        assertThat(storedPayments).hasSize(1);
        assertThat(emailCount.get()).isEqualTo(1);
        assertThat(order.getStatus()).isEqualTo("COMPLETED");
    }

    @Test
    void schedulerUpdateStatusUsesPessimisticRowLock() {
        Orders unpaid = new Orders();
        unpaid.setId(301L);
        unpaid.setStatus("UNPAID");
        unpaid.setOrderItems(List.of());

        when(ordersRepository.findByIdForUpdate(301L)).thenReturn(Optional.of(unpaid));

        ordersService.updateStatus(301L, "CANCELLED");

        verify(ordersRepository).findByIdForUpdate(301L);
        assertThat(unpaid.getStatus()).isEqualTo("CANCELLED");
    }

    private Map<String, String> signVnPayParams(Map<String, String> rawParams) {
        Map<String, String> sorted = new TreeMap<>(rawParams);
        StringBuilder hashData = new StringBuilder();
        Iterator<Map.Entry<String, String>> it = sorted.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (e.getValue() != null && !e.getValue().isEmpty()) {
                hashData.append(e.getKey()).append('=').append(URLEncoder.encode(e.getValue(), StandardCharsets.US_ASCII));
                if (it.hasNext()) hashData.append('&');
            }
        }
        String validHash = VNPayConfig.hmacSHA512("MY_VNPAY_TEST_SECRET_KEY_123456", hashData.toString());
        Map<String, String> signed = new HashMap<>(sorted);
        signed.put("vnp_SecureHash", validHash);
        return signed;
    }

    @Test
    void updateOrderAddressesRejectsCompletedOrdersEvenForOwner() {
        authenticateCustomer(12L);
        Orders completedOrder = new Orders();
        completedOrder.setId(88L);
        completedOrder.setStatus("COMPLETED");

        when(ordersRepository.findByIdAndUseraddressesAccountId(88L, 12L)).thenReturn(Optional.of(completedOrder));

        assertThatThrownBy(() -> ordersService.updateOrderAddresses(88L, 5L))
                .isInstanceOf(com.example.MyProject.common.exception.BusinessException.class)
                .hasMessageContaining("chờ thanh toán");
    }

    private Account authenticateCustomer(Long id) {
        Account account = new Account();
        account.setId(id);
        account.setAccountname("Khách Test");
        account.setGmail("khach@test.vn");
        account.setRole("USER");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(account, null, account.getAuthorities())
        );
        return account;
    }
}
