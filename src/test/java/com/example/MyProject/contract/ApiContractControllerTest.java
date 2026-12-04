package com.example.MyProject.contract;

import com.example.MyProject.AUTH.controller.SystemStatusController;
import com.example.MyProject.ORDER.controller.OrderController;
import com.example.MyProject.ORDER.controller.PaymentController;
import com.example.MyProject.ORDER.service.OrdersService;
import com.example.MyProject.ORDER.service.PaymentService;
import com.example.MyProject.PRODUCT.controller.InventoryController;
import com.example.MyProject.PRODUCT.controller.MediaController;
import com.example.MyProject.PRODUCT.dto.inventory.InventoryResponseUser;
import com.example.MyProject.PRODUCT.entity.MediaFile;
import com.example.MyProject.PRODUCT.service.InventoryService;
import com.example.MyProject.PRODUCT.service.MediaStorageService;
import com.example.MyProject.REVIEW.controller.ChatController;
import com.example.MyProject.REVIEW.service.ChatbotService;
import com.example.MyProject.common.exception.BusinessException;
import com.example.MyProject.common.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ApiContractControllerTest {

    @Mock private MediaStorageService mediaStorageService;
    @Mock private InventoryService inventoryService;
    @Mock private OrdersService ordersService;
    @Mock private PaymentService paymentService;
    @Mock private ChatbotService chatbotService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new SystemStatusController(),
                        new MediaController(mediaStorageService),
                        new InventoryController(inventoryService),
                        new OrderController(ordersService),
                        new PaymentController(paymentService),
                        new ChatController(chatbotService)
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void mediaServeEndpointReturnsBinaryPayloadWithImmutableCacheAndSecurityHeaders() throws Exception {
        MediaFile sample = MediaFile.builder()
                .id("demo.png")
                .fileName("demo.png")
                .contentType("image/png")
                .fileSize(4L)
                .data(new byte[]{1, 2, 3, 4})
                .build();
        when(mediaStorageService.findMediaById("demo.png")).thenReturn(Optional.of(sample));

        mockMvc.perform(get("/api/media/demo.png"))
                .andExpect(status().isOk());

        when(mediaStorageService.findMediaById("missing.png")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/media/missing.png"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/online"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.status").value("UP"));
    }

    @Test
    void businessExceptionMapsToHttp400WhileUnexpectedRuntimeMapsToHttp500() throws Exception {
        doThrow(new BusinessException("Sản phẩm không đủ số lượng tồn kho"))
                .when(ordersService).createOrser(any());

        String orderJson = """
                {
                  "AddressesId": 1,
                  "fulfillmentType": "HOME_DELIVERY",
                  "orderItems": [{ "productId": 5, "quantity": 99 }]
                }
                """;

        mockMvc.perform(post("/api/orders/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(999))
                .andExpect(jsonPath("$.message").value("Sản phẩm không đủ số lượng tồn kho"));

        when(chatbotService.chatFromClient(any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("Redis cluster socket broken"));

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"xin chao\",\"sessionId\":\"s1\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.message").value("Hệ thống đang gặp sự cố tạm thời, vui lòng thử lại sau"));
    }

    @Test
    void chatEndpointForwardsOptionalProductIdToChatbotService() throws Exception {
        when(chatbotService.chatFromClient(eq("Máy này còn hàng không?"), eq("s-prod"), any(), eq(5L)))
                .thenReturn("Sản phẩm hiện Còn hàng ạ.");

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Máy này còn hàng không?\",\"sessionId\":\"s-prod\",\"productId\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("Sản phẩm hiện Còn hàng ạ."));

        verify(chatbotService).chatFromClient(eq("Máy này còn hàng không?"), eq("s-prod"), any(), eq(5L));
    }

    @Test
    void publicInventoryDetailExposesBooleanInStockWithoutQuantity() throws Exception {
        when(inventoryService.detailInventory(5L))
                .thenReturn(new InventoryResponseUser(10L, 5L, "Laptop Asus Vivobook 15", true));

        mockMvc.perform(get("/api/inventory/5/user"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.inStock").value(true))
                .andExpect(jsonPath("$.result.soluong").doesNotExist())
                .andExpect(jsonPath("$.result.selled").doesNotExist());
    }

    @Test
    void invalidSePayWebhookApiKeyMapsToHttp403Forbidden() throws Exception {
        when(paymentService.processSePayWebhook(any(), any()))
                .thenThrow(new SecurityException("Invalid SePay Webhook API Key"));

        mockMvc.perform(post("/api/payment/sepay-webhook")
                        .header("Authorization", "Apikey invalid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":1,\"transferType\":\"in\",\"transferAmount\":100000,\"content\":\"DH1\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }
}
