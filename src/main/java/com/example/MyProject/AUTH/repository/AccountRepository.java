package com.example.MyProject.AUTH.repository;


import com.example.MyProject.AUTH.entity.Account;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AccountRepository extends JpaRepository<Account,Long> {
        List<Account> findByGmailOrAccountname(String gmail, String accountname);
        List<Account> findByGmailContainingIgnoreCaseOrAccountnameContainingIgnoreCaseOrderByIdAsc(String gmail, String accountname);
        boolean existsBygmail(String gmail);
        Optional<Account> findBygmail(String gmail);
        Optional<Account> findByGoogleid(String googleId);
        List<Account> findByRoleContainingIgnoreCase(String role);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        List<Account> findByEnabledTrueAndRoleContainingIgnoreCaseOrderByIdAsc(String role);
}
