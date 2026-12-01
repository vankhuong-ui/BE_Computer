package com.example.MyProject.PRODUCT.dto.inventory;

public record InventoryResponse(
        Long id,
        Long productId,
        String productName,
        String productImage,
        String brandName,
        String categoryName,
        int soluong,
        int selled
) {
}
