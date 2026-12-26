package com.sattva.repository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.jpa.repository.JpaRepository;

import com.sattva.model.Order;

import com.sattva.enums.OrderStatus;

public interface OrderRepository extends JpaRepository<Order, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findForUpdate(@Param("id") String id);

    List<Order> findBySupplier_Id(String supplierId);

    // Get all retailer orders
    List<Order> findByRetailer_Id(String retailerId);

    //Get retailer orders by statuses
    List<Order> findByRetailer_IdAndStatusIn(String retailerId, List<OrderStatus> statuses);

    // Get retailer orders for specific supplier
    List<Order> findByRetailer_IdAndSupplier_Id(String retailerId,String supplierId);

    // Get supplier orders by statuses
    List<Order> findBySupplier_IdAndStatusIn(String supplierId,List<OrderStatus> statuses);

    // Get supplier orders for specific retailer
    List<Order> findBySupplier_IdAndRetailer_Id(String supplierId,String retailerId);

}

