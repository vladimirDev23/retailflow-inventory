package dev.retailflow.inventory.infrastructure.persistence;

import dev.retailflow.inventory.domain.StockItem;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockItemRepository extends JpaRepository<StockItem, UUID> {

    Optional<StockItem> findByWarehouseIdAndProductId(UUID warehouseId, UUID productId);

    @Query(
            """
            select s from StockItem s
            where s.warehouseId = :warehouseId and s.productId in :productIds
            order by s.productId
            """)
    List<StockItem> findAllForReservation(
            @Param("warehouseId") UUID warehouseId,
            @Param("productIds") Collection<UUID> productIds);

    @Query(
            value =
                    """
                    select s from StockItem s
                    join Product p on p.id = s.productId
                    where (:warehouseId is null or s.warehouseId = :warehouseId)
                      and (:sku is null or lower(p.sku) like lower(concat('%', :sku, '%')))
                    """,
            countQuery =
                    """
                    select count(s) from StockItem s
                    join Product p on p.id = s.productId
                    where (:warehouseId is null or s.warehouseId = :warehouseId)
                      and (:sku is null or lower(p.sku) like lower(concat('%', :sku, '%')))
                    """)
    Page<StockItem> search(
            @Param("warehouseId") UUID warehouseId,
            @Param("sku") String sku,
            Pageable pageable);
}
