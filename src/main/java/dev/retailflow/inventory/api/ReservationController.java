package dev.retailflow.inventory.api;

import dev.retailflow.inventory.application.ReservationService;
import dev.retailflow.inventory.application.model.PageResult;
import dev.retailflow.inventory.application.model.ReservationView;
import dev.retailflow.inventory.domain.ReservationStatus;
import dev.retailflow.inventory.infrastructure.web.CorrelationIdFilter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/reservations")
public class ReservationController {

    private final ReservationService service;

    public ReservationController(ReservationService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'ORDER_SERVICE')")
    public ReservationView create(
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9._:-]{8,128}")
                    String key,
            @Valid @RequestBody CreateReservationRequest request,
            Authentication authentication) {
        return service.create(
                key,
                request.toCommand(),
                authentication.getName(),
                CorrelationIdFilter.current());
    }

    @PostMapping("/{reservationId}/commit")
    @PreAuthorize("hasAnyRole('ADMIN', 'ORDER_SERVICE')")
    public ReservationView commit(
            @PathVariable UUID reservationId,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9._:-]{8,128}")
                    String key,
            Authentication authentication) {
        return service.commit(
                reservationId,
                key,
                authentication.getName(),
                CorrelationIdFilter.current());
    }

    @PostMapping("/{reservationId}/release")
    @PreAuthorize("hasAnyRole('ADMIN', 'ORDER_SERVICE')")
    public ReservationView release(
            @PathVariable UUID reservationId,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9._:-]{8,128}")
                    String key,
            Authentication authentication) {
        return service.release(
                reservationId,
                key,
                authentication.getName(),
                CorrelationIdFilter.current());
    }

    @GetMapping("/{reservationId}")
    public ReservationView get(@PathVariable UUID reservationId) {
        return service.get(reservationId);
    }

    @GetMapping
    public PageResult<ReservationView> search(
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) ReservationStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.search(warehouseId, status, page, size);
    }
}

