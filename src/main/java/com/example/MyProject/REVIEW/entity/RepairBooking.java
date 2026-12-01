package com.example.MyProject.REVIEW.entity;

import com.example.MyProject.AUTH.entity.Account;
import com.example.MyProject.common.StoreConstants;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "repair_bookings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RepairBooking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private Account account;

    @Column(name = "customer_name", nullable = false, length = 150)
    private String customerName;

    @Column(name = "customer_phone", nullable = false, length = 30)
    private String customerPhone;

    @Column(name = "customer_email", length = 150)
    private String customerEmail;

    @Builder.Default
    @Column(name = "branch_name", nullable = false, length = 255)
    private String branchName = StoreConstants.STORE_NAME;

    @Builder.Default
    @Column(name = "service_method", nullable = false, length = 30)
    private String serviceMethod = "AT_STORE";

    @Column(name = "home_address", length = 500)
    private String homeAddress;

    @Column(name = "device_model", nullable = false, length = 255)
    private String deviceModel;

    @Column(name = "service_type", nullable = false, length = 150)
    private String serviceType;

    @Column(name = "issue_description", columnDefinition = "TEXT")
    private String issueDescription;

    @Column(name = "appointment_date", nullable = false, length = 30)
    private String appointmentDate;

    @Column(name = "appointment_time", nullable = false, length = 30)
    private String appointmentTime;

    @Builder.Default
    @Column(nullable = false, length = 30)
    private String status = "PENDING";

    @Column(name = "admin_note", columnDefinition = "TEXT")
    private String adminNote;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
