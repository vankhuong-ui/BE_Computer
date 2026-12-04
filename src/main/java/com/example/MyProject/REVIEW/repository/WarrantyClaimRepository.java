package com.example.MyProject.REVIEW.repository;

import com.example.MyProject.REVIEW.entity.WarrantyClaim;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WarrantyClaimRepository extends JpaRepository<WarrantyClaim, Long> {

    @EntityGraph(attributePaths = {"order", "product", "account"})
    Page<WarrantyClaim> findByAccountId(Long accountId, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"order", "product", "account"})
    Page<WarrantyClaim> findAll(Pageable pageable);

    @Query("SELECT COUNT(w) FROM WarrantyClaim w WHERE w.status IS NULL OR UPPER(w.status) NOT IN ('COMPLETED', 'REJECTED')")
    long countActiveClaims();

    @EntityGraph(attributePaths = {"order", "product", "account"})
    @Query(
            value = """
                SELECT claim
                FROM WarrantyClaim claim
                WHERE (:status = '' OR UPPER(claim.status) = :status)
                  AND (
                    :keywordPattern = ''
                    OR LOWER(COALESCE(claim.serialCode, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(claim.contactPhone, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(claim.issueType, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(claim.description, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(claim.product.nameProduct, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(claim.account.gmail, '')) LIKE :keywordPattern
                    OR (:orderId > 0 AND claim.order.id = :orderId)
                  )
                """,
            countQuery = """
                SELECT COUNT(claim)
                FROM WarrantyClaim claim
                WHERE (:status = '' OR UPPER(claim.status) = :status)
                  AND (
                    :keywordPattern = ''
                    OR LOWER(COALESCE(claim.serialCode, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(claim.contactPhone, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(claim.issueType, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(claim.description, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(claim.product.nameProduct, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(claim.account.gmail, '')) LIKE :keywordPattern
                    OR (:orderId > 0 AND claim.order.id = :orderId)
                  )
                """
    )
    Page<WarrantyClaim> searchAdminClaims(
            @Param("status") String status,
            @Param("keywordPattern") String keywordPattern,
            @Param("orderId") Long orderId,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"order", "product", "account"})
    List<WarrantyClaim> findBySerialCodeIgnoreCaseOrOrderId(String serialCode, Long orderId);

    @EntityGraph(attributePaths = {"order", "product", "account"})
    List<WarrantyClaim> findBySerialCodeContainingIgnoreCase(String serialCode);

    Optional<WarrantyClaim> findFirstByOrderIdAndProductIdAndUnitNumberAndStatusIn(
            Long orderId,
            Long productId,
            Integer unitNumber,
            List<String> statuses
    );
}
