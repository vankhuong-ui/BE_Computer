package com.example.MyProject.PRODUCT.dto.product.response;

import java.util.List;

public record ProductExcelImportResult(
        int totalRows,
        int createdCount,
        int updatedCount,
        int failedCount,
        List<ExcelImportError> errors
) {
}
