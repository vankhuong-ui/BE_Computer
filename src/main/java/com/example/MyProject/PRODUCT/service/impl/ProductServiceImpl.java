package com.example.MyProject.PRODUCT.service.impl;

import com.example.MyProject.PRODUCT.dto.inventory.InventoryRequest;
import com.example.MyProject.PRODUCT.dto.product.request.RequestProduct;
import com.example.MyProject.PRODUCT.dto.product.response.ResponseProduct;
import com.example.MyProject.PRODUCT.dto.product.response.ResponseSearchProduct;
import com.example.MyProject.PRODUCT.entity.Brands;
import com.example.MyProject.PRODUCT.entity.Categories;
import com.example.MyProject.PRODUCT.entity.Inventory;
import com.example.MyProject.PRODUCT.entity.ProductImage;
import com.example.MyProject.PRODUCT.entity.Products;
import com.example.MyProject.PRODUCT.mapper.ProductMapper;
import com.example.MyProject.PRODUCT.repository.BrandsRepository;
import com.example.MyProject.PRODUCT.repository.CategoriesRepository;
import com.example.MyProject.PRODUCT.repository.InventoryRepository;
import com.example.MyProject.PRODUCT.repository.ProductImageRepository;
import com.example.MyProject.PRODUCT.repository.ProductRepository;
import com.example.MyProject.PRODUCT.service.CatalogReadCache;
import com.example.MyProject.PRODUCT.service.InventoryService;
import com.example.MyProject.PRODUCT.service.ProductService;
import com.example.MyProject.REVIEW.dto.review.ProductRatingSummary;
import com.example.MyProject.REVIEW.service.ReviewStatsService;
import com.example.MyProject.common.SecurityUtils;
import com.example.MyProject.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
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
    private final ProductImageRepository productImageRepository;
    private final InventoryService inventoryService;
    private final ReviewStatsService reviewStatsService;
    @Autowired(required = false)
    private CatalogReadCache catalogReadCache;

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
        List<String> gallery = normalizeGallery(requestProduct.images(), requestProduct.image());
        entity.setImage(gallery.isEmpty() ? "" : gallery.get(0));
        entity.setWarrantyMonths(resolveDefaultWarranty(requestProduct.warrantyMonths(), entity.getCategories()));

        Products saved = productRepository.save(entity);
        syncProductGallery(saved, gallery);

        int initQty = (requestProduct.initialStock() != null && requestProduct.initialStock() >= 0)
                ? requestProduct.initialStock()
                : 0;
        inventoryService.upsertExactStockByProduct(saved, initQty);
        evictCatalogCache();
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
        if (requestProduct.images() != null || (requestProduct.image() != null && !requestProduct.image().isBlank())) {
            List<String> gallery = normalizeGallery(requestProduct.images(), requestProduct.image());
            products.setImage(gallery.isEmpty() ? "" : gallery.get(0));
            syncProductGallery(products, gallery);
        }
        products.setWarrantyMonths(resolveDefaultWarranty(
                requestProduct.warrantyMonths() != null ? requestProduct.warrantyMonths() : products.getWarrantyMonths(),
                products.getCategories()
        ));
        Products saved = productRepository.save(products);
        if (requestProduct.initialStock() != null && requestProduct.initialStock() >= 0) {
            inventoryService.upsertExactStockByProduct(saved, requestProduct.initialStock());
        }
        evictCatalogCache();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ResponseProduct> listWithCategories(Long id, Pageable pageable) {
        return enrichProductPage(productRepository.findByCategories_Id(id, pageable));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ResponseProduct> listWithBrands(Long id, Pageable pageable) {
        return enrichProductPage(productRepository.findByBrands_Id(id, pageable));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ResponseProduct> listWithCategoriesAndBrands(Long categoryId, Long brandId, Pageable pageable) {
        return enrichProductPage(productRepository.findByBrands_IdAndCategories_Id(brandId, categoryId, pageable));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ResponseProduct> ListAll(Pageable pageable) {
        return enrichProductPage(productRepository.findAll(pageable));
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
            Boolean inStockOnly,
            String reviewFilter,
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
        String normReviewFilter = (reviewFilter != null && !reviewFilter.isBlank() && !"ALL".equalsIgnoreCase(reviewFilter.trim()))
                ? reviewFilter.trim().toUpperCase(Locale.ROOT)
                : "";
        boolean stockFilter = Boolean.TRUE.equals(inStockOnly);

        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        String sm = sortMode != null ? sortMode.trim().toLowerCase() : "newest";

        boolean cacheablePublicRead = catalogReadCache != null
                && !SecurityUtils.isCurrentAdmin()
                && keywordPattern == null
                && normReviewFilter.isEmpty();

        if (cacheablePublicRead) {
            String cacheKey = "catalog:"
                    + Objects.toString(normGroup, "ALL") + ":"
                    + Objects.toString(categoryId, "0") + ":"
                    + Objects.toString(brandId, "0") + ":"
                    + Objects.toString(minPrice, "") + ":"
                    + Objects.toString(maxPrice, "") + ":"
                    + stockFilter + ":" + sm + ":" + safePage + ":" + safeSize;
            String finalNormGroup = normGroup;
            return catalogReadCache.getOrLoad(cacheKey, () -> queryCatalogPage(
                    finalNormGroup, categoryId, brandId, null, minPrice, maxPrice,
                    stockFilter, "", sm, safePage, safeSize));
        }

        return queryCatalogPage(
                normGroup, categoryId, brandId, keywordPattern, minPrice, maxPrice,
                stockFilter, normReviewFilter, sm, safePage, safeSize);
    }

    private Page<ResponseProduct> queryCatalogPage(
            String normGroup,
            Long categoryId,
            Long brandId,
            String keywordPattern,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            boolean stockFilter,
            String normReviewFilter,
            String sm,
            int safePage,
            int safeSize
    ) {
        Page<Products> productPage;
        if (!normReviewFilter.isEmpty() || "most_reviewed".equals(sm)) {
            productPage = productRepository.filterByReviewCriteria(
                    normGroup != null ? normGroup : "",
                    categoryId != null && categoryId > 0 ? categoryId : -1L,
                    brandId != null && brandId > 0 ? brandId : -1L,
                    keywordPattern != null ? keywordPattern : "",
                    normReviewFilter,
                    PageRequest.of(safePage, safeSize)
            );
        } else if ("featured".equals(sm) || "bestselling".equals(sm)) {
            productPage = productRepository.filterSingleStoreFeatured(
                    normGroup, categoryId, brandId, keywordPattern, minPrice, maxPrice,
                    stockFilter, PageRequest.of(safePage, safeSize)
            );
        } else {
            Sort sort = switch (sm) {
                case "price_asc" -> Sort.by(Sort.Order.asc("price").nullsLast(), Sort.Order.desc("id"));
                case "price_desc" -> Sort.by(Sort.Order.desc("price").nullsLast(), Sort.Order.desc("id"));
                default -> Sort.by(Sort.Order.desc("id"));
            };
            productPage = productRepository.filterSingleStoreCatalog(
                    normGroup, categoryId, brandId, keywordPattern, minPrice, maxPrice,
                    stockFilter, PageRequest.of(safePage, safeSize, sort)
            );
        }

        return enrichProductPage(productPage);
    }

    private void evictCatalogCache() {
        if (catalogReadCache != null) {
            catalogReadCache.evictAll();
        }
    }

    @Override
    @Transactional
    public void deleteProduct(Long id) {
        if (id == null || !productRepository.existsById(id)) {
            throw new BusinessException("Sản phẩm không tồn tại hoặc đã bị xóa");
        }
        List<Inventory> invRows = inventoryRepository.findAllByProducts_Id(id);
        int totalStock = invRows.stream().mapToInt(i -> Math.max(0, i.getSoluong())).sum();
        if (totalStock > 0) {
            throw new BusinessException("Sản phẩm vẫn còn " + totalStock + " tồn kho trong kho, hãy chỉnh tồn kho về 0 trước khi xóa!");
        }
        ProductRatingSummary ratingSummary = reviewStatsService.getRatingSummariesByProductIds(List.of(id)).get(id);
        if (ratingSummary != null && ratingSummary.reviewCount() > 0) {
            throw new BusinessException("Sản phẩm đang có " + ratingSummary.reviewCount() + " đánh giá của khách hàng, vui lòng xóa đánh giá trước khi xóa sản phẩm.");
        }
        try {
            if (!invRows.isEmpty()) {
                inventoryRepository.deleteAll(invRows);
            }
            productImageRepository.deleteByProductId(id);
            productRepository.deleteById(id);
            productRepository.flush();
            evictCatalogCache();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException("Sản phẩm đã phát sinh trong đơn hàng hoặc giỏ hàng nên không thể xóa vĩnh viễn.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseSearchProduct searchProduct(String nameProduct, Pageable pageable) {
        String kw = nameProduct != null ? nameProduct.trim() : "";
        Page<Products> pageproduct = productRepository.searchByKeyword(kw, pageable);
        Page<ResponseProduct> enrichedPage = enrichProductPage(pageproduct);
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
        return enrichProductList(List.of(p)).get(0);
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseProduct getBySlug(String slug) {
        if (slug == null || slug.isBlank()) {
            throw new BusinessException("Thiếu đường dẫn sản phẩm (slug)");
        }
        Products p = productRepository.findBySlugWithBrandAndCategory(slug.trim())
                .orElseThrow(() -> new BusinessException("Không tìm thấy sản phẩm: " + slug));
        return enrichProductList(List.of(p)).get(0);
    }

    @Override
    @Transactional(readOnly = true)
    public Products requireProductById(Long productId) {
        if (productId == null) {
            throw new BusinessException("Mã sản phẩm không được để trống");
        }
        return productRepository.findByIdWithBrandAndCategory(productId)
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

    private Page<ResponseProduct> enrichProductPage(Page<Products> page) {
        List<ResponseProduct> list = enrichProductList(page.getContent());
        return new PageImpl<>(list, page.getPageable(), page.getTotalElements());
    }

    private List<ResponseProduct> enrichProductList(List<Products> products) {
        if (products.isEmpty()) return List.of();
        List<Long> pIds = products.stream().map(Products::getId).filter(Objects::nonNull).toList();
        List<Inventory> invRows = pIds.isEmpty() ? List.of() : inventoryRepository.findByProducts_IdIn(pIds);
        List<ProductImage> imgRows = pIds.isEmpty() ? List.of() : productImageRepository.findByProduct_IdInOrderBySortOrderAscIdAsc(pIds);
        Map<Long, ProductRatingSummary> ratingMap = pIds.isEmpty()
                ? Map.of()
                : reviewStatsService.getRatingSummariesByProductIds(pIds);

        Map<Long, Integer> stockByProduct = new HashMap<>();
        for (Inventory inv : invRows) {
            if (inv.getProducts() != null && inv.getProducts().getId() != null) {
                stockByProduct.merge(inv.getProducts().getId(), Math.max(0, inv.getSoluong()), Integer::sum);
            }
        }

        Map<Long, List<String>> galleryByProduct = new HashMap<>();
        for (ProductImage pi : imgRows) {
            if (pi.getProduct() != null && pi.getProduct().getId() != null && pi.getImageUrl() != null && !pi.getImageUrl().isBlank()) {
                galleryByProduct.computeIfAbsent(pi.getProduct().getId(), k -> new ArrayList<>())
                        .add(pi.getImageUrl().trim());
            }
        }

        boolean isAdmin = SecurityUtils.isCurrentAdmin();
        List<ResponseProduct> result = new ArrayList<>(products.size());
        for (Products p : products) {
            ResponseProduct base = productMapper.toReponse(p);
            int totalStock = stockByProduct.getOrDefault(p.getId(), 0);
            ProductRatingSummary ratingSummary = ratingMap.get(p.getId());
            Double avgRating = ratingSummary != null ? ratingSummary.avgRating() : null;
            Long reviewCount = ratingSummary != null ? ratingSummary.reviewCount() : 0L;
            String groupType = base.groupType() != null && !base.groupType().isBlank() ? base.groupType() : "LAPTOP";

            List<String> images = galleryByProduct.getOrDefault(p.getId(), List.of());
            if (images.isEmpty() && base.image() != null && !base.image().isBlank()) {
                images = List.of(base.image().trim());
            }
            String coverImage = !images.isEmpty() ? images.get(0) : (base.image() != null ? base.image() : "");
            Integer warranty = p.getWarrantyMonths() != null && p.getWarrantyMonths() > 0 ? p.getWarrantyMonths() : 12;

            result.add(new ResponseProduct(
                    base.id(),
                    base.nameProduct(),
                    base.slug(),
                    base.price(),
                    warranty,
                    base.specs(),
                    coverImage,
                    images,
                    base.description(),
                    base.brandsId(),
                    base.categoriesId(),
                    base.brandsName(),
                    base.categoriesName(),
                    groupType,
                    isAdmin ? totalStock : null,
                    avgRating,
                    reviewCount,
                    totalStock > 0
            ));
        }
        return result;
    }

    private List<String> normalizeGallery(List<String> images, String coverFallback) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        if (images != null) {
            for (String url : images) {
                if (url != null && !url.isBlank()) {
                    set.add(url.trim());
                }
            }
        }
        if (set.isEmpty() && coverFallback != null && !coverFallback.isBlank()) {
            set.add(coverFallback.trim());
        }
        return new ArrayList<>(set);
    }

    private void syncProductGallery(Products product, List<String> gallery) {
        if (product == null || product.getId() == null) return;
        productImageRepository.deleteByProductId(product.getId());
        for (int i = 0; i < gallery.size(); i++) {
            productImageRepository.save(ProductImage.builder()
                    .product(product)
                    .imageUrl(gallery.get(i))
                    .sortOrder(i)
                    .build());
        }
    }

    private int resolveDefaultWarranty(Integer requested, Categories category) {
        if (requested != null && requested > 0) {
            return requested;
        }
        if (category != null && category.getGroupType() != null) {
            return switch (category.getGroupType().toUpperCase(Locale.ROOT)) {
                case "PC" -> 36;
                case "ACCESSORY" -> 12;
                default -> 24;
            };
        }
        return 24;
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
