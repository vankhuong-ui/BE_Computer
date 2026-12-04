package com.example.MyProject.AUTH.repository;

import com.example.MyProject.AUTH.entity.WebNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface WebNotificationRepository extends JpaRepository<WebNotification, Long> {

    Page<WebNotification> findByAccount_IdOrderByCreatedAtDesc(Long accountId, Pageable pageable);

    long countByAccount_IdAndReadFalse(Long accountId);

    Optional<WebNotification> findByIdAndAccount_Id(Long id, Long accountId);

    @Modifying
    @Query("UPDATE WebNotification n SET n.read = true WHERE n.account.id = :accountId AND n.read = false")
    int markAllReadByAccountId(@Param("accountId") Long accountId);

    @Modifying
    @Query("DELETE FROM WebNotification n WHERE n.id = :id AND n.account.id = :accountId")
    int deleteByIdAndAccountId(@Param("id") Long id, @Param("accountId") Long accountId);

    @Modifying
    @Query("DELETE FROM WebNotification n WHERE n.account.id = :accountId")
    int deleteAllByAccountId(@Param("accountId") Long accountId);
}
