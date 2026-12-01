package com.example.MyProject.PRODUCT.mapper;

import com.example.MyProject.PRODUCT.dto.inventory.InventoryRequest;
import com.example.MyProject.PRODUCT.dto.inventory.InventoryResponse;
import com.example.MyProject.PRODUCT.entity.Inventory;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;

@Mapper(
        componentModel = "spring",
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE,
        unmappedTargetPolicy = ReportingPolicy.IGNORE
)
public interface InventoryMapper {

    @Mapping(target = "products.id", source = "productId")
    Inventory toEntity(InventoryRequest inventoryRequest);

    @Mapping(target = "productId", source = "products.id")
    @Mapping(target = "productName", source = "products.nameProduct")
    @Mapping(target = "productImage", source = "products.image")
    @Mapping(target = "brandName", source = "products.brands.nameBrands")
    @Mapping(target = "categoryName", source = "products.categories.nameCategories")
    InventoryResponse toResponse(Inventory inventory);
}
