package com.sattva.repository;

import com.sattva.model.CreditAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

public interface CreditRepository extends JpaRepository<CreditAccount, String> {
    List<CreditAccount> findBySupplierIdAndStatus(String supplierId, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CreditAccount> findByIdAndSupplier_Id(String creditAccountId, String supplierId);

    Optional<CreditAccount> findFirstByRetailer_IdAndSupplier_IdOrderByCreatedAtDesc(String retailerId, String supplierId);


}
