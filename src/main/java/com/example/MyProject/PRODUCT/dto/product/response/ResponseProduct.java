package com.example.MyProject.PRODUCT.dto.product.response;

import java.math.BigDecimal;
import java.util.List;

public record ResponseProduct(
        Long id,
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
        String brandsName,
        String categoriesName,
        String groupType,
        Integer totalStock,
        Double avgRating,
        Long reviewCount,
        Boolean inStock
) {
}
