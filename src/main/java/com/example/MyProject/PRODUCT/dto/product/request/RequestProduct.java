package com.example.MyProject.PRODUCT.dto.product.request;

import java.math.BigDecimal;
import java.util.List;

public record RequestProduct(
        String nameProduct,
        String slug,
        BigDecimal price,
        Integer warrantyMonths,
        String specs,
        String image,
        List<String> images,
        String description,
        Long brandsId,
        Long categoriesId,
        Integer initialStock
) {
}
