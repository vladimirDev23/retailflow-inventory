package dev.retailflow.inventory.infrastructure.persistence;

import dev.retailflow.inventory.domain.Reservation;
import dev.retailflow.inventory.domain.ReservationStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

    @Override
    @EntityGraph(attributePaths = "lines")
    java.util.Optional<Reservation> findById(UUID id);

    @EntityGraph(attributePaths = "lines")
    List<Reservation> findTop100ByStatusAndExpiresAtLessThanEqualOrderByExpiresAt(
            ReservationStatus status, Instant expiresAt);

    @Query(
            """
            select r from Reservation r
            where (:warehouseId is null or r.warehouseId = :warehouseId)
              and (:status is null or r.status = :status)
            """)
    Page<Reservation> search(
            @Param("warehouseId") UUID warehouseId,
            @Param("status") ReservationStatus status,
            Pageable pageable);
}
