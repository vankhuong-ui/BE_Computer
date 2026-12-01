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

    @EntityGraph(attributePaths = {"order", "product", "account"})
    @Query(
            value = """
                SELECT claim
                FROM WarrantyClaim claim
                WHERE (:status IS NULL OR UPPER(claim.status) = :status)
                  AND (
                    :keyword IS NULL
                    OR LOWER(COALESCE(claim.serialCode, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(claim.contactPhone, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(claim.issueType, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(claim.description, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(claim.product.nameProduct, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(claim.account.gmail, '')) LIKE CONCAT('%', :keyword, '%')
                    OR (:orderId IS NOT NULL AND claim.order.id = :orderId)
                  )
                """,
            countQuery = """
                SELECT COUNT(claim)
                FROM WarrantyClaim claim
                WHERE (:status IS NULL OR UPPER(claim.status) = :status)
                  AND (
                    :keyword IS NULL
                    OR LOWER(COALESCE(claim.serialCode, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(claim.contactPhone, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(claim.issueType, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(claim.description, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(claim.product.nameProduct, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(claim.account.gmail, '')) LIKE CONCAT('%', :keyword, '%')
                    OR (:orderId IS NOT NULL AND claim.order.id = :orderId)
                  )
                """
    )
    Page<WarrantyClaim> searchAdminClaims(
            @Param("status") String status,
            @Param("keyword") String keyword,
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
