package com.sattva.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.sattva.model.Retailer;

public interface RetailerRepository extends JpaRepository<Retailer, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Retailer r where r.id = :id")
    Optional<Retailer> findForUpdate(@Param("id") String id);
    
}
