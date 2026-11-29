package com.example.MyProject.PRODUCT.repository;

import com.example.MyProject.PRODUCT.entity.Products;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProductRepository extends JpaRepository<Products, Long> {
    @Override
    @EntityGraph(attributePaths = {"brands", "categories"})
    Page<Products> findAll(Pageable pageable);

    @EntityGraph(attributePaths = {"brands", "categories"})
    Page<Products> findByCategories_Id(Long id, Pageable pageable);

    @EntityGraph(attributePaths = {"brands", "categories"})
    Page<Products> findByBrands_Id(Long id, Pageable pageable);

    @EntityGraph(attributePaths = {"brands", "categories"})
    Page<Products> findByBrands_IdAndCategories_Id(Long brandId, Long categoryId, Pageable pageable);

    Optional<Products> findByNameProduct(String name);

    Optional<Products> findBySlug(String slug);

    @Query("SELECT p FROM Products p LEFT JOIN FETCH p.brands LEFT JOIN FETCH p.categories WHERE p.id = :id")
    Optional<Products> findByIdWithBrandAndCategory(@Param("id") Long id);

    @Query("SELECT p FROM Products p LEFT JOIN FETCH p.brands LEFT JOIN FETCH p.categories WHERE LOWER(p.slug) = LOWER(:slug)")
    Optional<Products> findBySlugWithBrandAndCategory(@Param("slug") String slug);

    List<Products> findByNameProductContainingIgnoreCase(String nameProduct);

    @Query(
            value = "SELECT p FROM Products p LEFT JOIN FETCH p.brands LEFT JOIN FETCH p.categories " +
                    "WHERE LOWER(p.nameProduct) LIKE LOWER(CONCAT('%', :kw, '%')) " +
                    "OR LOWER(COALESCE(p.specs, '')) LIKE LOWER(CONCAT('%', :kw, '%')) " +
                    "OR LOWER(COALESCE(p.brands.nameBrands, '')) LIKE LOWER(CONCAT('%', :kw, '%')) " +
                    "OR LOWER(COALESCE(p.categories.nameCategories, '')) LIKE LOWER(CONCAT('%', :kw, '%'))",
            countQuery = "SELECT COUNT(p) FROM Products p LEFT JOIN p.brands LEFT JOIN p.categories " +
                    "WHERE LOWER(p.nameProduct) LIKE LOWER(CONCAT('%', :kw, '%')) " +
                    "OR LOWER(COALESCE(p.specs, '')) LIKE LOWER(CONCAT('%', :kw, '%')) " +
                    "OR LOWER(COALESCE(p.brands.nameBrands, '')) LIKE LOWER(CONCAT('%', :kw, '%')) " +
                    "OR LOWER(COALESCE(p.categories.nameCategories, '')) LIKE LOWER(CONCAT('%', :kw, '%'))"
    )
    Page<Products> searchByKeyword(@Param("kw") String keyword, Pageable pageable);

    @Query("SELECT p FROM Products p LEFT JOIN FETCH p.brands LEFT JOIN FETCH p.categories ORDER BY p.id DESC")
    List<Products> findAllWithBrandAndCategory();

    @Query(
            value = "SELECT p FROM Products p LEFT JOIN FETCH p.brands b LEFT JOIN FETCH p.categories c " +
                    "WHERE (:categoryId IS NULL OR c.id = :categoryId) " +
                    "AND (:brandId IS NULL OR b.id = :brandId) " +
                    "AND (:groupType IS NULL OR UPPER(COALESCE(c.groupType, 'LAPTOP')) = :groupType) " +
                    "AND (:minPrice IS NULL OR p.price >= :minPrice) " +
                    "AND (:maxPrice IS NULL OR p.price <= :maxPrice) " +
                    "AND (:keywordPattern IS NULL " +
                    "     OR LOWER(p.nameProduct) LIKE :keywordPattern " +
                    "     OR LOWER(COALESCE(p.specs, '')) LIKE :keywordPattern " +
                    "     OR LOWER(COALESCE(b.nameBrands, '')) LIKE :keywordPattern " +
                    "     OR LOWER(COALESCE(c.nameCategories, '')) LIKE :keywordPattern) " +
                    "AND (:inStockOnly = false OR EXISTS (" +
                    "     SELECT 1 FROM Inventory i JOIN i.branch br " +
                    "     WHERE i.products = p AND br.active = true AND i.soluong > 0 " +
                    "     AND (:branchId IS NULL OR br.id = :branchId) " +
                    "     AND (:city IS NULL OR LOWER(br.city) = :city)" +
                    "))",
            countQuery = "SELECT COUNT(p) FROM Products p LEFT JOIN p.brands b LEFT JOIN p.categories c " +
                    "WHERE (:categoryId IS NULL OR c.id = :categoryId) " +
                    "AND (:brandId IS NULL OR b.id = :brandId) " +
                    "AND (:groupType IS NULL OR UPPER(COALESCE(c.groupType, 'LAPTOP')) = :groupType) " +
                    "AND (:minPrice IS NULL OR p.price >= :minPrice) " +
                    "AND (:maxPrice IS NULL OR p.price <= :maxPrice) " +
                    "AND (:keywordPattern IS NULL " +
                    "     OR LOWER(p.nameProduct) LIKE :keywordPattern " +
                    "     OR LOWER(COALESCE(p.specs, '')) LIKE :keywordPattern " +
                    "     OR LOWER(COALESCE(b.nameBrands, '')) LIKE :keywordPattern " +
                    "     OR LOWER(COALESCE(c.nameCategories, '')) LIKE :keywordPattern) " +
                    "AND (:inStockOnly = false OR EXISTS (" +
                    "     SELECT 1 FROM Inventory i JOIN i.branch br " +
                    "     WHERE i.products = p AND br.active = true AND i.soluong > 0 " +
                    "     AND (:branchId IS NULL OR br.id = :branchId) " +
                    "     AND (:city IS NULL OR LOWER(br.city) = :city)" +
                    "))"
    )
    Page<Products> filterCatalogPage(
            @Param("groupType") String groupType,
            @Param("categoryId") Long categoryId,
            @Param("brandId") Long brandId,
            @Param("keywordPattern") String keywordPattern,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("branchId") Long branchId,
            @Param("city") String city,
            @Param("inStockOnly") boolean inStockOnly,
            Pageable pageable
    );

    @Query(
            value = "SELECT p FROM Products p LEFT JOIN FETCH p.brands b LEFT JOIN FETCH p.categories c " +
                    "WHERE (:categoryId IS NULL OR c.id = :categoryId) " +
                    "AND (:brandId IS NULL OR b.id = :brandId) " +
                    "AND (:groupType IS NULL OR UPPER(COALESCE(c.groupType, 'LAPTOP')) = :groupType) " +
                    "AND (:minPrice IS NULL OR p.price >= :minPrice) " +
                    "AND (:maxPrice IS NULL OR p.price <= :maxPrice) " +
                    "AND (:keywordPattern IS NULL " +
                    "     OR LOWER(p.nameProduct) LIKE :keywordPattern " +
                    "     OR LOWER(COALESCE(p.specs, '')) LIKE :keywordPattern " +
                    "     OR LOWER(COALESCE(b.nameBrands, '')) LIKE :keywordPattern " +
                    "     OR LOWER(COALESCE(c.nameCategories, '')) LIKE :keywordPattern) " +
                    "AND (:inStockOnly = false OR EXISTS (" +
                    "     SELECT 1 FROM Inventory i JOIN i.branch br " +
                    "     WHERE i.products = p AND br.active = true AND i.soluong > 0 " +
                    "     AND (:branchId IS NULL OR br.id = :branchId) " +
                    "     AND (:city IS NULL OR LOWER(br.city) = :city)" +
                    ")) " +
                    "ORDER BY " +
                    "CASE WHEN EXISTS (" +
                    "     SELECT 1 FROM Inventory i1 JOIN i1.branch br1 " +
                    "     WHERE i1.products = p AND br1.active = true AND i1.soluong > 0 " +
                    "     AND (:branchId IS NULL OR br1.id = :branchId) " +
                    "     AND (:city IS NULL OR LOWER(br1.city) = :city)" +
                    ") THEN 1 ELSE 0 END DESC, " +
                    "COALESCE((SELECT SUM(CASE WHEN i2.soluong > 0 THEN i2.soluong ELSE 0 END) " +
                    "     FROM Inventory i2 JOIN i2.branch br2 WHERE i2.products = p AND br2.active = true), 0) DESC, " +
                    "p.id DESC",
            countQuery = "SELECT COUNT(p) FROM Products p LEFT JOIN p.brands b LEFT JOIN p.categories c " +
                    "WHERE (:categoryId IS NULL OR c.id = :categoryId) " +
                    "AND (:brandId IS NULL OR b.id = :brandId) " +
                    "AND (:groupType IS NULL OR UPPER(COALESCE(c.groupType, 'LAPTOP')) = :groupType) " +
                    "AND (:minPrice IS NULL OR p.price >= :minPrice) " +
                    "AND (:maxPrice IS NULL OR p.price <= :maxPrice) " +
                    "AND (:keywordPattern IS NULL " +
                    "     OR LOWER(p.nameProduct) LIKE :keywordPattern " +
                    "     OR LOWER(COALESCE(p.specs, '')) LIKE :keywordPattern " +
                    "     OR LOWER(COALESCE(b.nameBrands, '')) LIKE :keywordPattern " +
                    "     OR LOWER(COALESCE(c.nameCategories, '')) LIKE :keywordPattern) " +
                    "AND (:inStockOnly = false OR EXISTS (" +
                    "     SELECT 1 FROM Inventory i JOIN i.branch br " +
                    "     WHERE i.products = p AND br.active = true AND i.soluong > 0 " +
                    "     AND (:branchId IS NULL OR br.id = :branchId) " +
                    "     AND (:city IS NULL OR LOWER(br.city) = :city)" +
                    "))"
    )
    Page<Products> filterCatalogFeaturedPage(
            @Param("groupType") String groupType,
            @Param("categoryId") Long categoryId,
            @Param("brandId") Long brandId,
            @Param("keywordPattern") String keywordPattern,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("branchId") Long branchId,
            @Param("city") String city,
            @Param("inStockOnly") boolean inStockOnly,
            Pageable pageable
    );
}
