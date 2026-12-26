package com.sattva.repository;

import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.jpa.repository.JpaRepository;

import com.sattva.model.Invoice;

public interface InvoiceRepository extends JpaRepository<Invoice, String> {

    @Query("select distinct i from Invoice i join i.invoiceOrderItems line where line.orderItem.order.id = :orderId order by i.invoiceDate asc")
    List<Invoice> findForOrder(@Param("orderId") String orderId);

    // Fetch all invoices by supplier ID
    List<Invoice> findBySupplier_Id(String supplierId);

    // Fetch all invoices by retailer ID
    List<Invoice> findByRetailer_Id(String retailerId);

    // Fetch all invoices by shop ID
    List<Invoice> findByShop_Id(String shopId);
}