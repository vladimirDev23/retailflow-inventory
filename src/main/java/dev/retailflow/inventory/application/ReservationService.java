package dev.retailflow.inventory.application;

import dev.retailflow.inventory.application.model.PageResult;
import dev.retailflow.inventory.application.model.ReservationActionCommand;
import dev.retailflow.inventory.application.model.ReservationCommand;
import dev.retailflow.inventory.application.model.ReservationView;
import dev.retailflow.inventory.domain.BusinessRuleViolation;
import dev.retailflow.inventory.domain.EntityNotFoundException;
import dev.retailflow.inventory.domain.Product;
import dev.retailflow.inventory.domain.Reservation;
import dev.retailflow.inventory.domain.ReservationLine;
import dev.retailflow.inventory.domain.ReservationStatus;
import dev.retailflow.inventory.domain.StockItem;
import dev.retailflow.inventory.domain.StockMovement;
import dev.retailflow.inventory.domain.StockMovementType;
import dev.retailflow.inventory.domain.Warehouse;
import dev.retailflow.inventory.infrastructure.config.InventoryProperties;
import dev.retailflow.inventory.infrastructure.persistence.ProductRepository;
import dev.retailflow.inventory.infrastructure.persistence.ReservationRepository;
import dev.retailflow.inventory.infrastructure.persistence.StockItemRepository;
import dev.retailflow.inventory.infrastructure.persistence.StockMovementRepository;
import dev.retailflow.inventory.infrastructure.persistence.WarehouseRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservationService {

    private final ReservationRepository reservationRepository;
    private final StockItemRepository stockRepository;
    private final StockMovementRepository movementRepository;
    private final WarehouseRepository warehouseRepository;
    private final ProductRepository productRepository;
    private final IdempotentExecutor idempotentExecutor;
    private final OutboxService outboxService;
    private final InventoryProperties properties;
    private final Clock clock;

    public ReservationService(
            ReservationRepository reservationRepository,
            StockItemRepository stockRepository,
            StockMovementRepository movementRepository,
            WarehouseRepository warehouseRepository,
            ProductRepository productRepository,
            IdempotentExecutor idempotentExecutor,
            OutboxService outboxService,
            InventoryProperties properties,
            Clock clock) {
        this.reservationRepository = reservationRepository;
        this.stockRepository = stockRepository;
        this.movementRepository = movementRepository;
        this.warehouseRepository = warehouseRepository;
        this.productRepository = productRepository;
        this.idempotentExecutor = idempotentExecutor;
        this.outboxService = outboxService;
        this.properties = properties;
        this.clock = clock;
    }

    public ReservationView create(
            String key, ReservationCommand command, String actor, String correlationId) {
        return idempotentExecutor.execute(
                "reservations:create",
                key,
                command,
                ReservationView.class,
                () -> doCreate(command, actor, correlationId));
    }

    public ReservationView commit(
            UUID reservationId, String key, String actor, String correlationId) {
        ReservationActionCommand command =
                new ReservationActionCommand(reservationId, "commit");
        return idempotentExecutor.execute(
                "reservations:" + reservationId + ":commit",
                key,
                command,
                ReservationView.class,
                () -> doComplete(reservationId, true, actor, correlationId));
    }

    public ReservationView release(
            UUID reservationId, String key, String actor, String correlationId) {
        ReservationActionCommand command =
                new ReservationActionCommand(reservationId, "release");
        return idempotentExecutor.execute(
                "reservations:" + reservationId + ":release",
                key,
                command,
                ReservationView.class,
                () -> doComplete(reservationId, false, actor, correlationId));
    }

    @Transactional(readOnly = true)
    public ReservationView get(UUID reservationId) {
        return ReservationView.from(requireReservation(reservationId));
    }

    @Transactional(readOnly = true)
    public PageResult<ReservationView> search(
            UUID warehouseId, ReservationStatus status, int page, int size) {
        return PageResult.from(
                reservationRepository
                        .search(
                                warehouseId,
                                status,
                                PageRequest.of(
                                        page, size, Sort.by("createdAt").descending()))
                        .map(ReservationView::from));
    }

    private ReservationView doCreate(
            ReservationCommand command, String actor, String correlationId) {
        validateLines(command.lines());
        Warehouse warehouse =
                warehouseRepository
                        .findById(command.warehouseId())
                        .filter(Warehouse::isActive)
                        .orElseThrow(() -> new EntityNotFoundException(
                                "warehouse_not_found", "Active warehouse was not found"));
        Instant now = Instant.now(clock);
        Duration ttl = resolveTtl(command.expiresInSeconds());
        Instant expiresAt = now.plus(ttl);
        Set<UUID> productIds =
                command.lines().stream()
                        .map(ReservationCommand.Line::productId)
                        .collect(Collectors.toSet());
        requireActiveProducts(productIds);

        Map<UUID, StockItem> stocks =
                stockRepository.findAllForReservation(warehouse.getId(), productIds).stream()
                        .collect(Collectors.toMap(StockItem::getProductId, Function.identity()));
        if (stocks.size() != productIds.size()) {
            throw new BusinessRuleViolation(
                    "insufficient_stock", "One or more products have no stock at this warehouse");
        }

        Reservation reservation =
                Reservation.create(
                        command.orderReference(), warehouse.getId(), expiresAt, now);
        List<ReservationCommand.Line> orderedLines =
                command.lines().stream()
                        .sorted(java.util.Comparator.comparing(
                                line -> line.productId().toString()))
                        .toList();
        for (ReservationCommand.Line line : orderedLines) {
            StockItem stock = stocks.get(line.productId());
            stock.reserve(line.quantity(), now);
            reservation.addLine(stock.getId(), line.productId(), line.quantity());
            movementRepository.save(
                    StockMovement.record(
                            stock.getId(),
                            StockMovementType.RESERVED,
                            0,
                            line.quantity(),
                            reservation.getId().toString(),
                            actor,
                            correlationId,
                            now));
        }

        stockRepository.saveAllAndFlush(stocks.values());
        reservationRepository.saveAndFlush(reservation);
        ReservationView view = ReservationView.from(reservation);
        outboxService.enqueue(
                "Reservation",
                reservation.getId(),
                "StockReserved",
                reservationEvent(view, now));
        return view;
    }

    private ReservationView doComplete(
            UUID reservationId, boolean commit, String actor, String correlationId) {
        Reservation reservation = requireReservation(reservationId);
        Instant now = Instant.now(clock);
        Map<UUID, StockItem> stocks = stockItemsById(reservation.getLines());

        for (ReservationLine line : reservation.getLines()) {
            StockItem stock = requireStock(stocks, line.getStockItemId());
            if (commit) {
                stock.commit(line.getQuantity(), now);
            } else {
                stock.release(line.getQuantity(), now);
            }
            movementRepository.save(
                    StockMovement.record(
                            stock.getId(),
                            commit
                                    ? StockMovementType.RESERVATION_COMMITTED
                                    : StockMovementType.RELEASED,
                            commit ? -line.getQuantity() : 0,
                            -line.getQuantity(),
                            reservation.getId().toString(),
                            actor,
                            correlationId,
                            now));
        }
        if (commit) {
            reservation.commit(now);
        } else {
            reservation.release(now);
        }
        stockRepository.saveAllAndFlush(stocks.values());
        reservationRepository.saveAndFlush(reservation);
        ReservationView view = ReservationView.from(reservation);
        outboxService.enqueue(
                "Reservation",
                reservation.getId(),
                commit ? "ReservationCommitted" : "ReservationReleased",
                reservationEvent(view, now));
        return view;
    }

    private Reservation requireReservation(UUID reservationId) {
        return reservationRepository
                .findById(reservationId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "reservation_not_found", "Reservation was not found"));
    }

    private void requireActiveProducts(Set<UUID> ids) {
        List<Product> products = productRepository.findAllById(ids);
        if (products.size() != ids.size() || products.stream().anyMatch(product -> !product.isActive())) {
            throw new EntityNotFoundException(
                    "product_not_found", "One or more active products were not found");
        }
    }

    private Map<UUID, StockItem> stockItemsById(Collection<ReservationLine> lines) {
        Set<UUID> ids =
                lines.stream().map(ReservationLine::getStockItemId).collect(Collectors.toSet());
        Map<UUID, StockItem> stocks =
                stockRepository.findAllById(ids).stream()
                        .collect(Collectors.toMap(StockItem::getId, Function.identity()));
        if (stocks.size() != ids.size()) {
            throw new IllegalStateException("Reservation references a missing stock item");
        }
        return stocks;
    }

    private static StockItem requireStock(Map<UUID, StockItem> stocks, UUID id) {
        StockItem stock = stocks.get(id);
        if (stock == null) {
            throw new IllegalStateException("Reservation references a missing stock item");
        }
        return stock;
    }

    private Duration resolveTtl(Long expiresInSeconds) {
        Duration ttl =
                expiresInSeconds == null
                        ? properties.reservations().defaultTtl()
                        : Duration.ofSeconds(expiresInSeconds);
        if (ttl.isZero()
                || ttl.isNegative()
                || ttl.compareTo(properties.reservations().maxTtl()) > 0) {
            throw new BusinessRuleViolation(
                    "invalid_expiration",
                    "Reservation TTL must be positive and no longer than "
                            + properties.reservations().maxTtl());
        }
        return ttl;
    }

    private static void validateLines(List<ReservationCommand.Line> lines) {
        if (lines == null || lines.isEmpty()) {
            throw new BusinessRuleViolation(
                    "empty_reservation", "Reservation must contain at least one line");
        }
        Set<UUID> unique = new HashSet<>();
        for (ReservationCommand.Line line : lines) {
            if (line.productId() == null || line.quantity() <= 0) {
                throw new BusinessRuleViolation(
                        "invalid_reservation_line",
                        "Every reservation line requires a product and positive quantity");
            }
            if (!unique.add(line.productId())) {
                throw new BusinessRuleViolation(
                        "duplicate_product",
                        "A product may appear only once in a reservation");
            }
        }
    }

    private static Map<String, Object> reservationEvent(
            ReservationView view, Instant occurredAt) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("reservationId", view.id());
        payload.put("orderReference", view.orderReference());
        payload.put("warehouseId", view.warehouseId());
        payload.put("status", view.status());
        payload.put("expiresAt", view.expiresAt());
        payload.put("lines", view.lines());
        payload.put("occurredAt", occurredAt);
        return payload;
    }
}

