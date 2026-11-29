package com.example.MyProject.PRODUCT.service;

import com.example.MyProject.PRODUCT.dto.product.response.ProductExcelImportResult;
import org.springframework.web.multipart.MultipartFile;

public interface ProductExcelService {
    byte[] generateTemplateWorkbook();
    byte[] exportCatalogWorkbook(String groupType);
    ProductExcelImportResult importCatalogWorkbook(MultipartFile file);
}
