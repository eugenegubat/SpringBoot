package com.grocerypos.repository;

import com.grocerypos.model.Sale;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import java.util.List;

public interface SaleRepository extends JpaRepository<Sale, Long> {
    @EntityGraph(attributePaths = "items")
    List<Sale> findAllByOrderByCreatedAtDesc();
}
