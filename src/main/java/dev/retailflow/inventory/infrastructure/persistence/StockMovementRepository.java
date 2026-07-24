package dev.retailflow.inventory.infrastructure.persistence;

import dev.retailflow.inventory.domain.StockMovement;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockMovementRepository extends JpaRepository<StockMovement, UUID> {

    Page<StockMovement> findAllByStockItemId(UUID stockItemId, Pageable pageable);
}

