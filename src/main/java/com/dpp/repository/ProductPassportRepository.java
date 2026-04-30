package com.dpp.repository;

import com.dpp.entity.ProductPassport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProductPassportRepository extends JpaRepository<ProductPassport, String> {

    Optional<ProductPassport> findByProductCode(String productCode);

    List<ProductPassport> findByCategory(String category);

    List<ProductPassport> findByStatus(ProductPassport.PassportStatus status);

    List<ProductPassport> findByBatchId(String batchId);

    // Find all passports NOT yet in a batch (ready for batch creation)
    @Query("SELECT p FROM ProductPassport p WHERE p.status = 'HASHED' AND p.batchId IS NULL")
    List<ProductPassport> findHashedUnbatched();

    // Full text search across product name and manufacturer
    @Query("SELECT p FROM ProductPassport p WHERE " +
           "LOWER(p.productName) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
           "LOWER(p.manufacturerName) LIKE LOWER(CONCAT('%', :query, '%'))")
    List<ProductPassport> searchByNameOrManufacturer(@Param("query") String query);

    boolean existsByProductCode(String productCode);
}
