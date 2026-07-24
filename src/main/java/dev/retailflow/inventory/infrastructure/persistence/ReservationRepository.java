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

  @Query(
      """
            select r.id from Reservation r
            where r.status = :status
              and r.expiresAt <= :expiresAt
            order by r.expiresAt
            """)
  List<UUID> findDueIds(
      @Param("status") ReservationStatus status,
      @Param("expiresAt") Instant expiresAt,
      Pageable pageable);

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
