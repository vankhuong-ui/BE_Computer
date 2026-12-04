package com.example.MyProject.ORDER.service;

import com.example.MyProject.ORDER.mapper.OrdersMapper;
import com.example.MyProject.ORDER.repository.CartRepository;
import com.example.MyProject.ORDER.repository.OrdersRepository;
import com.example.MyProject.ORDER.service.impl.OrdersServiceImpl;
import com.example.MyProject.AUTH.service.UseraddressService;
import com.example.MyProject.PRODUCT.mapper.InventoryMapper;
import com.example.MyProject.PRODUCT.repository.InventoryRepository;
import com.example.MyProject.PRODUCT.repository.ProductRepository;
import com.example.MyProject.PRODUCT.service.InventoryService;
import com.example.MyProject.PRODUCT.service.ProductService;
import com.example.MyProject.PRODUCT.service.impl.InventoryServiceImpl;
import com.example.MyProject.REVIEW.repository.RepairBookingRepository;
import com.example.MyProject.REVIEW.repository.WarrantyClaimRepository;
import com.example.MyProject.REVIEW.service.impl.RepairBookingServiceImpl;
import com.example.MyProject.REVIEW.service.impl.WarrantyServiceImpl;
import com.example.MyProject.ORDER.service.OrderNotificationService;
import com.example.MyProject.ORDER.service.RedisCartService;
import com.example.MyProject.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class AdminSearchFiltersTest {

    @Test
    void orderAdminSearchNormalizesStatusAndFindsExactOrderNumber() {
        OrdersRepository repository = mock(OrdersRepository.class);
        Pageable pageable = PageRequest.of(0, 10);
        when(repository.findOrderIdsByFilters("COMPLETED", "%123%", 123L, pageable))
                .thenReturn(Page.empty(pageable));
        OrdersServiceImpl service = new OrdersServiceImpl(
                mock(OrdersMapper.class),
                repository,
                mock(CartRepository.class),
                mock(RedisCartService.class),
                mock(OrderNotificationService.class),
                mock(UseraddressService.class),
                mock(ProductService.class),
                mock(InventoryService.class)
        );

        assertThat(service.getAllOrders(pageable, "completed", " #123 ")).isEmpty();
        verify(repository).findOrderIdsByFilters("COMPLETED", "%123%", 123L, pageable);
    }

    @Test
    void orderAdminSearchRejectsUnknownStatusBeforeQuerying() {
        OrdersRepository repository = mock(OrdersRepository.class);
        OrdersServiceImpl service = ordersService(repository);

        assertThatThrownBy(() -> service.getAllOrders(PageRequest.of(0, 10), "SHIPPED", null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Trạng thái đơn hàng");
        verifyNoInteractions(repository);
    }

    @Test
    void repairAdminSearchPassesGlobalFiltersToRepository() {
        RepairBookingRepository repository = mock(RepairBookingRepository.class);
        Pageable pageable = PageRequest.of(0, 20);
        when(repository.searchAdminBookings("PENDING", "AT_HOME", "%latitude%", pageable))
                .thenReturn(Page.empty(pageable));
        RepairBookingServiceImpl service = new RepairBookingServiceImpl(repository, null);

        assertThat(service.getAllBookings(pageable, "pending", "at_home", " Latitude ")).isEmpty();
        verify(repository).searchAdminBookings("PENDING", "AT_HOME", "%latitude%", pageable);
    }

    @Test
    void warrantyAdminSearchPassesStatusAndKeywordToRepository() {
        WarrantyClaimRepository repository = mock(WarrantyClaimRepository.class);
        Pageable pageable = PageRequest.of(0, 20);
        when(repository.searchAdminClaims("REPAIRING", "%sn-123%", -1L, pageable))
                .thenReturn(Page.empty(pageable));
        WarrantyServiceImpl service = new WarrantyServiceImpl(repository, null);

        assertThat(service.getAllClaims(pageable, "repairing", " SN-123 ")).isEmpty();
        verify(repository).searchAdminClaims("REPAIRING", "%sn-123%", -1L, pageable);
    }

    @Test
    void emptyAdminFiltersPassNonNullSentinelsToAvoidPostgresNullConcatError() {
        Pageable pageable = PageRequest.of(0, 15);

        OrdersRepository ordersRepo = mock(OrdersRepository.class);
        when(ordersRepo.findOrderIdsByFilters("", "", -1L, pageable)).thenReturn(Page.empty(pageable));
        assertThat(ordersService(ordersRepo).getAllOrders(pageable, null, "   ")).isEmpty();
        verify(ordersRepo).findOrderIdsByFilters("", "", -1L, pageable);

        RepairBookingRepository repairRepo = mock(RepairBookingRepository.class);
        when(repairRepo.searchAdminBookings("", "", "", pageable)).thenReturn(Page.empty(pageable));
        assertThat(new RepairBookingServiceImpl(repairRepo, null).getAllBookings(pageable, "ALL", null, "")).isEmpty();
        verify(repairRepo).searchAdminBookings("", "", "", pageable);

        WarrantyClaimRepository warrantyRepo = mock(WarrantyClaimRepository.class);
        when(warrantyRepo.searchAdminClaims("", "", -1L, pageable)).thenReturn(Page.empty(pageable));
        assertThat(new WarrantyServiceImpl(warrantyRepo, null).getAllClaims(pageable, null, null)).isEmpty();
        verify(warrantyRepo).searchAdminClaims("", "", -1L, pageable);

        InventoryRepository inventoryRepo = mock(InventoryRepository.class);
        when(inventoryRepo.searchWarehouseInventory("", "", pageable)).thenReturn(Page.empty(pageable));
        InventoryServiceImpl inventoryService = new InventoryServiceImpl(
                mock(ProductRepository.class), inventoryRepo, mock(InventoryMapper.class)
        );
        assertThat(inventoryService.showInventory(null, "ALL", pageable)).isEmpty();
        verify(inventoryRepo).searchWarehouseInventory("", "", pageable);
    }

    private OrdersServiceImpl ordersService(OrdersRepository repository) {
        return new OrdersServiceImpl(
                mock(OrdersMapper.class),
                repository,
                mock(CartRepository.class),
                mock(RedisCartService.class),
                mock(OrderNotificationService.class),
                mock(UseraddressService.class),
                mock(ProductService.class),
                mock(InventoryService.class)
        );
    }
}
