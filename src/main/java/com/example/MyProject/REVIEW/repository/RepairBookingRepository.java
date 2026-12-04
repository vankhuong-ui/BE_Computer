package com.example.MyProject.REVIEW.repository;

import com.example.MyProject.REVIEW.entity.RepairBooking;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface RepairBookingRepository extends JpaRepository<RepairBooking, Long> {

    @EntityGraph(attributePaths = {"account"})
    Page<RepairBooking> findByAccountId(Long accountId, Pageable pageable);

    @Query("SELECT COUNT(r) FROM RepairBooking r WHERE r.status IS NULL OR UPPER(r.status) IN ('PENDING', 'CONFIRMED')")
    long countPendingOrConfirmed();

    @EntityGraph(attributePaths = {"account"})
    @Query(
            value = """
                SELECT booking
                FROM RepairBooking booking
                WHERE (:status = '' OR UPPER(booking.status) = :status)
                  AND (:serviceMethod = '' OR UPPER(booking.serviceMethod) = :serviceMethod)
                  AND (
                    :keywordPattern = ''
                    OR LOWER(COALESCE(booking.customerName, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(booking.customerPhone, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(booking.customerEmail, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(booking.deviceModel, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(booking.serviceType, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(booking.homeAddress, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(booking.issueDescription, '')) LIKE :keywordPattern
                  )
                """,
            countQuery = """
                SELECT COUNT(booking)
                FROM RepairBooking booking
                WHERE (:status = '' OR UPPER(booking.status) = :status)
                  AND (:serviceMethod = '' OR UPPER(booking.serviceMethod) = :serviceMethod)
                  AND (
                    :keywordPattern = ''
                    OR LOWER(COALESCE(booking.customerName, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(booking.customerPhone, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(booking.customerEmail, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(booking.deviceModel, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(booking.serviceType, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(booking.homeAddress, '')) LIKE :keywordPattern
                    OR LOWER(COALESCE(booking.issueDescription, '')) LIKE :keywordPattern
                  )
                """
    )
    Page<RepairBooking> searchAdminBookings(
            @Param("status") String status,
            @Param("serviceMethod") String serviceMethod,
            @Param("keywordPattern") String keywordPattern,
            Pageable pageable
    );
}
