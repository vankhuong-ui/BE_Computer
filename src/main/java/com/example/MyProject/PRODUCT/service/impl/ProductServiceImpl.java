package com.example.MyProject.PRODUCT.service.impl;

import com.example.MyProject.PRODUCT.dto.inventory.InventoryRequest;
import com.example.MyProject.PRODUCT.dto.product.request.RequestProduct;
import com.example.MyProject.PRODUCT.dto.product.response.ResponseProduct;
import com.example.MyProject.PRODUCT.dto.product.response.ResponseSearchProduct;
import com.example.MyProject.PRODUCT.entity.Brands;
import com.example.MyProject.PRODUCT.entity.Categories;
import com.example.MyProject.PRODUCT.entity.Inventory;
import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.PRODUCT.mapper.ProductMapper;
import com.example.MyProject.PRODUCT.repository.BrandsRepository;
import com.example.MyProject.PRODUCT.repository.CategoriesRepository;
import com.example.MyProject.PRODUCT.repository.InventoryRepository;
import com.example.MyProject.PRODUCT.repository.ProductRepository;
import com.example.MyProject.PRODUCT.service.InventoryService;
import com.example.MyProject.PRODUCT.service.ProductService;
import com.example.MyProject.REVIEW.dto.review.ProductRatingSummary;
import com.example.MyProject.REVIEW.service.ReviewStatsService;
import com.example.MyProject.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    private final ProductRepository productRepository;
    private final BrandsRepository brandsRepository;
    private final CategoriesRepository categoriesRepository;
    private final ProductMapper productMapper;
    private final InventoryRepository inventoryRepository;
    private final InventoryService inventoryService;
    private final ReviewStatsService reviewStatsService;

    @Override
    @Transactional
    public void createProduct(RequestProduct requestProduct) {
        Products entity = productMapper.toEntity(requestProduct);
        if (entity.getSlug() == null || entity.getSlug().isBlank()) {
            entity.setSlug(generateUniqueSlug(requestProduct.nameProduct()));
        }
        if (requestProduct.brandsId() != null) {
            Brands b = brandsRepository.findById(requestProduct.brandsId())
                    .orElseThrow(() -> new BusinessException("Thương hiệu không tồn tại"));
            entity.setBrands(b);
        }
        if (requestProduct.categoriesId() != null) {
            Categories c = categoriesRepository.findById(requestProduct.categoriesId())
                    .orElseThrow(() -> new BusinessException("Danh mục không tồn tại"));
            entity.setCategories(c);
        }
        Products saved = productRepository.save(entity);

        if (requestProduct.initialStock() != null && requestProduct.initialStock() >= 0) {
            inventoryService.createInventory(new InventoryRequest(
                    saved.getId(),
                    requestProduct.initialBranchId(),
                    requestProduct.initialStock(),
                    requestProduct.allBranches()
            ));
        }
    }

    @Override
    @Transactional
    public void updateProduct(Long id, RequestProduct requestProduct) {
        Products products = requireProductById(id);
        productMapper.updateProduct(requestProduct, products);
        if (requestProduct.brandsId() != null) {
            Brands b = brandsRepository.findById(requestProduct.brandsId())
                    .orElseThrow(() -> new BusinessException("Thương hiệu không tồn tại"));
            products.setBrands(b);
        }
        if (requestProduct.categoriesId() != null) {
            Categories c = categoriesRepository.findById(requestProduct.categoriesId())
                    .orElseThrow(() -> new BusinessException("Danh mục không tồn tại"));
            products.setCategories(c);
        }
        if (products.getSlug() == null || products.getSlug().isBlank()) {
            products.setSlug(generateUniqueSlug(products.getNameProduct()));
        }
        productRepository.save(products);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ResponseProduct> listWithCategories(Long id, Pageable pageable) {
        Page<Products> pageproduct = productRepository.findByCategories_Id(id, pageable);
        return enrichProductPage(pageproduct, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ResponseProduct> listWithBrands(Long id, Pageable pageable) {
        Page<Products> pageproduct = productRepository.findByBrands_Id(id, pageable);
        return enrichProductPage(pageproduct, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ResponseProduct> listWithCategoriesAndBrands(Long categoryId, Long brandId, Pageable pageable) {
        Page<Products> pageproduct = productRepository.findByBrands_IdAndCategories_Id(brandId, categoryId, pageable);
        return enrichProductPage(pageproduct, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ResponseProduct> ListAll(Pageable pageable) {
        Page<Products> pageproduct = productRepository.findAll(pageable);
        return enrichProductPage(pageproduct, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ResponseProduct> filterCatalog(
            String groupType,
            Long categoryId,
            Long brandId,
            String keyword,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String city,
            Long branchId,
            Boolean inStockOnly,
            String sortMode,
            int page,
            int size
    ) {
        String normGroup = (groupType != null && !groupType.isBlank()) ? groupType.trim().toUpperCase() : null;
        if ("ALL".equals(normGroup)) {
            normGroup = null;
        }
        String keywordPattern = (keyword != null && !keyword.isBlank())
                ? "%" + keyword.trim().toLowerCase() + "%"
                : null;
        String normCity = (branchId == null && city != null && !city.isBlank())
                ? city.trim().toLowerCase()
                : null;
        boolean stockFilter = Boolean.TRUE.equals(inStockOnly);

        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        String sm = sortMode != null ? sortMode.trim().toLowerCase() : "newest";

        Page<Products> productPage;
        if ("featured".equals(sm) || "bestselling".equals(sm)) {
            productPage = productRepository.filterCatalogFeaturedPage(
                    normGroup, categoryId, brandId, keywordPattern, minPrice, maxPrice,
                    branchId, normCity, stockFilter, PageRequest.of(safePage, safeSize)
            );
        } else {
            Sort sort = switch (sm) {
                case "price_asc" -> Sort.by(Sort.Order.asc("price").nullsLast(), Sort.Order.desc("id"));
                case "price_desc" -> Sort.by(Sort.Order.desc("price").nullsLast(), Sort.Order.desc("id"));
                default -> Sort.by(Sort.Order.desc("id"));
            };
            productPage = productRepository.filterCatalogPage(
                    normGroup, categoryId, brandId, keywordPattern, minPrice, maxPrice,
                    branchId, normCity, stockFilter, PageRequest.of(safePage, safeSize, sort)
            );
        }

        return enrichProductPage(productPage, branchId, city);
    }

    @Override
    @Transactional
    public void deleteProduct(Long id) {
        List<Inventory> inventories = inventoryRepository.findByProducts_Id(id);
        int totalStock = inventories.stream().mapToInt(i -> Math.max(0, i.getSoluong())).sum();
        if (totalStock > 0) {
            throw new BusinessException("Sản phẩm vẫn còn " + totalStock + " tồn kho tại các cơ sở, không thể xóa!");
        }
        inventoryRepository.deleteAll(inventories);
        productRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseSearchProduct searchProduct(String nameProduct, Pageable pageable) {
        String kw = nameProduct != null ? nameProduct.trim() : "";
        Page<Products> pageproduct = productRepository.searchByKeyword(kw, pageable);
        Page<ResponseProduct> enrichedPage = enrichProductPage(pageproduct, null, null);
        ResponseProduct first = enrichedPage.hasContent() ? enrichedPage.getContent().get(0) : null;
        return new ResponseSearchProduct(first, enrichedPage);
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseProduct Showonly(Long id) {
        if (id == null) {
            throw new BusinessException("Mã sản phẩm không được để trống");
        }
        Products p = productRepository.findByIdWithBrandAndCategory(id)
                .orElseThrow(() -> new BusinessException("Sản phẩm không tồn tại: #" + id));
        return enrichProductList(List.of(p), null, null).get(0);
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseProduct getBySlug(String slug) {
        if (slug == null || slug.isBlank()) {
            throw new BusinessException("Thiếu đường dẫn sản phẩm (slug)");
        }
        Products p = productRepository.findBySlugWithBrandAndCategory(slug.trim())
                .orElseThrow(() -> new BusinessException("Không tìm thấy sản phẩm: " + slug));
        return enrichProductList(List.of(p), null, null).get(0);
    }

    @Override
    @Transactional(readOnly = true)
    public Products requireProductById(Long productId) {
        if (productId == null) {
            throw new BusinessException("Mã sản phẩm không được để trống");
        }
        return productRepository.findById(productId)
                .orElseThrow(() -> new BusinessException("Sản phẩm không tồn tại: #" + productId));
    }

    @Override
    public ResponseProduct toProductResponse(Products product) {
        return productMapper.toReponse(product);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Products> findAllCatalogProductsWithBrandAndCategory() {
        return productRepository.findAllWithBrandAndCategory();
    }

    @Override
    @Transactional(readOnly = true)
    public long countTotalProducts() {
        return productRepository.count();
    }

    private Page<ResponseProduct> enrichProductPage(Page<Products> page, Long branchId, String city) {
        List<ResponseProduct> list = enrichProductList(page.getContent(), branchId, city);
        return new PageImpl<>(list, page.getPageable(), page.getTotalElements());
    }

    private List<ResponseProduct> enrichProductList(List<Products> products, Long branchId, String city) {
        if (products.isEmpty()) return List.of();
        List<Long> pIds = products.stream().map(Products::getId).filter(Objects::nonNull).toList();
        List<Object[]> stockRows = pIds.isEmpty() ? List.of() : inventoryRepository.findActiveStockSummaryByProductIds(pIds);
        Map<Long, ProductRatingSummary> ratingMap = pIds.isEmpty()
                ? Map.of()
                : reviewStatsService.getRatingSummariesByProductIds(pIds);

        boolean filterByBranch = branchId != null;
        boolean filterByCity = !filterByBranch && city != null && !city.isBlank();
        String trimmedCity = filterByCity ? city.trim() : null;

        Map<Long, int[]> stockStatsByProduct = new HashMap<>();
        for (Object[] row : stockRows) {
            if (row == null || row.length < 4 || row[0] == null) continue;
            Long pid = ((Number) row[0]).longValue();
            int q = row[1] != null ? Math.max(0, ((Number) row[1]).intValue()) : 0;
            Long rowBranchId = row[2] != null ? ((Number) row[2]).longValue() : null;
            String rowCity = row[3] != null ? row[3].toString() : null;

            int[] stats = stockStatsByProduct.computeIfAbsent(pid, k -> new int[3]);
            stats[0] += q; // totalStock
            if (q > 0) stats[2]++; // availBranches
            if (filterByBranch && branchId.equals(rowBranchId)) {
                stats[1] += q; // locStock
            } else if (filterByCity && rowCity != null && rowCity.equalsIgnoreCase(trimmedCity)) {
                stats[1] += q; // locStock
            }
        }

        List<ResponseProduct> result = new ArrayList<>(products.size());
        for (Products p : products) {
            ResponseProduct base = productMapper.toReponse(p);
            int[] stats = stockStatsByProduct.getOrDefault(p.getId(), new int[3]);

            int totalStock = stats[0];
            int effectiveLocStock = (filterByBranch || filterByCity) ? stats[1] : totalStock;
            int availBranches = stats[2];
            ProductRatingSummary ratingSummary = ratingMap.get(p.getId());
            Double avgRating = ratingSummary != null ? ratingSummary.avgRating() : null;
            Long reviewCount = ratingSummary != null ? ratingSummary.reviewCount() : 0L;
            String groupType = base.groupType() != null && !base.groupType().isBlank() ? base.groupType() : "LAPTOP";

            result.add(new ResponseProduct(
                    base.id(),
                    base.nameProduct(),
                    base.slug(),
                    base.price(),
                    base.specs(),
                    base.image(),
                    base.description(),
                    base.brandsId(),
                    base.categoriesId(),
                    base.brandsName(),
                    base.categoriesName(),
                    groupType,
                    totalStock,
                    effectiveLocStock,
                    availBranches,
                    avgRating,
                    reviewCount
            ));
        }
        return result;
    }

    private String generateUniqueSlug(String name) {
        String base = name == null ? "san-pham" : Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        if (base.isBlank()) base = "san-pham";
        String candidate = base;
        int suffix = 1;
        while (productRepository.findBySlug(candidate).isPresent()) {
            candidate = base + "-" + (suffix++);
        }
        return candidate;
    }
}
