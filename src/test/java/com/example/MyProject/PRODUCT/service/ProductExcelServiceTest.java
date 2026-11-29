package com.example.MyProject.PRODUCT.service;

import com.example.MyProject.PRODUCT.dto.product.response.ProductExcelImportResult;
import com.example.MyProject.PRODUCT.entity.Branch;
import com.example.MyProject.PRODUCT.entity.Brands;
import com.example.MyProject.PRODUCT.entity.Categories;
import com.example.MyProject.PRODUCT.entity.Inventory;
import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.PRODUCT.repository.BranchRepository;
import com.example.MyProject.PRODUCT.repository.BrandsRepository;
import com.example.MyProject.PRODUCT.repository.CategoriesRepository;
import com.example.MyProject.PRODUCT.repository.InventoryRepository;
import com.example.MyProject.PRODUCT.repository.ProductRepository;
import com.example.MyProject.PRODUCT.service.impl.ProductExcelServiceImpl;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductExcelServiceTest {

    @Mock private ProductRepository productRepository;
    @Mock private BrandsRepository brandsRepository;
    @Mock private CategoriesRepository categoriesRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private InventoryRepository inventoryRepository;

    private ProductExcelService productExcelService;

    @BeforeEach
    void setUp() {
        productExcelService = new ProductExcelServiceImpl(
                productRepository, brandsRepository, categoriesRepository, branchRepository, inventoryRepository
        );
    }

    @Test
    void generateTemplateAndImportValidAndInvalidRowsAccurately() throws Exception {
        byte[] templateBytes = productExcelService.generateTemplateWorkbook();
        assertThat(templateBytes).isNotEmpty();

        // Modify template: add 1 invalid row (price = 0) at row 4
        byte[] modifiedBytes;
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(templateBytes));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.getSheetAt(0);
            Row badRow = sheet.createRow(4);
            badRow.createCell(1).setCellValue("Sản phẩm lỗi giá");
            badRow.createCell(2).setCellValue("Dell");
            badRow.createCell(3).setCellValue("Laptop");
            badRow.createCell(4).setCellValue("LAPTOP");
            badRow.createCell(5).setCellValue(0);
            wb.write(out);
            modifiedBytes = out.toByteArray();
        }

        Branch hn = new Branch(); hn.setId(1L); hn.setCode("HN-THAIHA"); hn.setActive(true);
        Branch hcm = new Branch(); hcm.setId(2L); hcm.setCode("HCM-QUAN10"); hcm.setActive(true);
        Branch dn = new Branch(); dn.setId(3L); dn.setCode("DN-HAICHAU"); dn.setActive(true);
        when(branchRepository.findAllByOrderByIdAsc()).thenReturn(List.of(hn, hcm, dn));

        lenient().when(brandsRepository.findByNameBrandsIgnoreCase(anyString())).thenReturn(Optional.empty());
        lenient().when(brandsRepository.save(any(Brands.class))).thenAnswer(inv -> {
            Brands b = inv.getArgument(0);
            b.setId(10L);
            return b;
        });

        lenient().when(categoriesRepository.findByNameCategoriesIgnoreCase(anyString())).thenReturn(Optional.empty());
        lenient().when(categoriesRepository.findBySlugIgnoreCase(anyString())).thenReturn(Optional.empty());
        lenient().when(categoriesRepository.save(any(Categories.class))).thenAnswer(inv -> {
            Categories c = inv.getArgument(0);
            c.setId(20L);
            return c;
        });

        AtomicLong idGen = new AtomicLong(100L);
        lenient().when(productRepository.findBySlug(anyString())).thenReturn(Optional.empty());
        lenient().when(productRepository.findByNameProduct(anyString())).thenReturn(Optional.empty());
        lenient().when(productRepository.save(any(Products.class))).thenAnswer(inv -> {
            Products p = inv.getArgument(0);
            p.setId(idGen.getAndIncrement());
            return p;
        });

        lenient().when(inventoryRepository.findByProducts_IdAndBranch_Id(any(), any())).thenReturn(Optional.empty());
        lenient().when(inventoryRepository.save(any(Inventory.class))).thenAnswer(inv -> inv.getArgument(0));

        MockMultipartFile file = new MockMultipartFile(
                "file", "import.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                modifiedBytes
        );

        ProductExcelImportResult result = productExcelService.importCatalogWorkbook(file);
        assertThat(result.totalRows()).isEqualTo(4);
        assertThat(result.createdCount()).isEqualTo(3);
        assertThat(result.updatedCount()).isEqualTo(0);
        assertThat(result.failedCount()).isEqualTo(1);
        assertThat(result.errors()).hasSize(1);
        assertThat(result.errors().get(0).row()).isEqualTo(5);
    }
}
