package com.sattva.repository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.jpa.repository.JpaRepository;

import com.sattva.model.Product;

public interface ProductRepository extends JpaRepository<Product, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.productId = :id")
    Optional<Product> findForUpdate(@Param("id") String id);

    List<Product> findBySubCategory_Id(String subCategoryId);

    // duplicate check using imageUrl (BEST UNIQUE FIELD)
    boolean existsByImageUrl(String imageUrl);

    Optional<Product> findByImageUrl(String imageUrl);

    // Fetch all products that belong to a specific supplier
    List<Product> findBySupplier_Id(String supplierId);

    // //Finding all the product based on category
    // List<Product> findByCategory_Id(String categoryId);

    List<Product> findTop5ByNameIgnoreCaseContaining(String keyword);

    void deleteAllByIdInBatch(Iterable<String> ids);
}