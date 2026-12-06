package com.example.MyProject.REVIEW.repository;

import com.example.MyProject.REVIEW.entity.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    @EntityGraph(attributePaths = {"product", "order", "order.useraddresses", "order.useraddresses.account"})
    Page<Review> findByProductId(Long productId, Pageable pageable);

    @EntityGraph(attributePaths = {"product", "order", "order.useraddresses", "order.useraddresses.account"})
    Optional<Review> findWithDetailsById(Long id);

    boolean existsByOrderIdAndProductId(Long orderId, Long productId);

    @Query("""
        SELECT AVG(r.rating)
        FROM Review r
        WHERE r.product.id = :productId
    """)
    Optional<Double> findAverageRatingByProductId(
            @Param("productId") Long productId
    );

    long countByProductId(Long productId);

    @Query("SELECT r.product.id, AVG(r.rating), COUNT(r) FROM Review r WHERE r.product.id IN :productIds GROUP BY r.product.id")
    List<Object[]> findRatingSummariesByProductIds(@Param("productIds") List<Long> productIds);

    @Query(
            value = """
                    SELECT r FROM Review r
                    LEFT JOIN FETCH r.product p
                    LEFT JOIN FETCH r.order o
                    LEFT JOIN FETCH o.useraddresses ua
                    LEFT JOIN FETCH ua.account acc
                    WHERE (:productId <= 0 OR p.id = :productId)
                      AND (:rating <= 0 OR r.rating = :rating)
                      AND (:maxRating <= 0 OR r.rating <= :maxRating)
                      AND (:keywordPattern = ''
                           OR LOWER(COALESCE(r.comment, '')) LIKE :keywordPattern
                           OR LOWER(COALESCE(p.nameProduct, '')) LIKE :keywordPattern
                           OR LOWER(COALESCE(acc.accountname, '')) LIKE :keywordPattern
                           OR LOWER(COALESCE(o.receiverName, '')) LIKE :keywordPattern
                           OR LOWER(COALESCE(ua.username, '')) LIKE :keywordPattern)
                    """,
            countQuery = """
                    SELECT COUNT(r) FROM Review r
                    LEFT JOIN r.product p
                    LEFT JOIN r.order o
                    LEFT JOIN o.useraddresses ua
                    LEFT JOIN ua.account acc
                    WHERE (:productId <= 0 OR p.id = :productId)
                      AND (:rating <= 0 OR r.rating = :rating)
                      AND (:maxRating <= 0 OR r.rating <= :maxRating)
                      AND (:keywordPattern = ''
                           OR LOWER(COALESCE(r.comment, '')) LIKE :keywordPattern
                           OR LOWER(COALESCE(p.nameProduct, '')) LIKE :keywordPattern
                           OR LOWER(COALESCE(acc.accountname, '')) LIKE :keywordPattern
                           OR LOWER(COALESCE(o.receiverName, '')) LIKE :keywordPattern
                           OR LOWER(COALESCE(ua.username, '')) LIKE :keywordPattern)
                    """
    )
    Page<Review> filterAdminReviews(
            @Param("productId") long productId,
            @Param("rating") int rating,
            @Param("maxRating") int maxRating,
            @Param("keywordPattern") String keywordPattern,
            Pageable pageable
    );
}
