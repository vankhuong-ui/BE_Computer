package com.example.MyProject.PRODUCT.dto.product.response;

public record ExcelImportError(
        int row,
        String productName,
        String message
) {
}
