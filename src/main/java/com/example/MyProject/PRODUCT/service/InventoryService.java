package com.example.MyProject.PRODUCT.service;

import com.example.MyProject.PRODUCT.dto.inventory.InventoryRequest;
import com.example.MyProject.PRODUCT.dto.inventory.InventoryResponse;
import com.example.MyProject.PRODUCT.dto.inventory.InventoryResponseUser;
import com.example.MyProject.PRODUCT.entity.Inventory;
import com.example.MyProject.PRODUCT.entity.Products;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface InventoryService {
    void createInventory(InventoryRequest inventoryRequest);
    void upsertExactStockByProduct(Products product, int exactStock);
    void updateSoluong(Long id, int luongnhap);
    void adjustSoluong(Long id, int exactSoluong);
    Page<InventoryResponse> showInventory(String keyword, String stockState, Pageable pageable);
    InventoryResponse searchInventory(String nameProduct);
    InventoryResponseUser detailInventory(Long productId);

    void allocateStockForOrder(Products product, int quantity);
    void restoreStock(Long productId, int quantity);
    List<Inventory> findInventoriesByProductIds(List<Long> productIds);
    List<Inventory> findAllInventories();
}
