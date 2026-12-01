package com.example.MyProject.REVIEW.repository;

import com.example.MyProject.REVIEW.entity.RepairBooking;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface RepairBookingRepository extends JpaRepository<RepairBooking, Long> {
    Page<RepairBooking> findByAccountId(Long accountId, Pageable pageable);

    @Query(
            value = """
                SELECT booking
                FROM RepairBooking booking
                WHERE (:status IS NULL OR UPPER(booking.status) = :status)
                  AND (:serviceMethod IS NULL OR UPPER(booking.serviceMethod) = :serviceMethod)
                  AND (
                    :keyword IS NULL
                    OR LOWER(COALESCE(booking.customerName, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(booking.customerPhone, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(booking.customerEmail, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(booking.deviceModel, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(booking.serviceType, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(booking.homeAddress, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(booking.issueDescription, '')) LIKE CONCAT('%', :keyword, '%')
                  )
                """,
            countQuery = """
                SELECT COUNT(booking)
                FROM RepairBooking booking
                WHERE (:status IS NULL OR UPPER(booking.status) = :status)
                  AND (:serviceMethod IS NULL OR UPPER(booking.serviceMethod) = :serviceMethod)
                  AND (
                    :keyword IS NULL
                    OR LOWER(COALESCE(booking.customerName, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(booking.customerPhone, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(booking.customerEmail, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(booking.deviceModel, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(booking.serviceType, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(booking.homeAddress, '')) LIKE CONCAT('%', :keyword, '%')
                    OR LOWER(COALESCE(booking.issueDescription, '')) LIKE CONCAT('%', :keyword, '%')
                  )
                """
    )
    Page<RepairBooking> searchAdminBookings(
            @Param("status") String status,
            @Param("serviceMethod") String serviceMethod,
            @Param("keyword") String keyword,
            Pageable pageable
    );
}
