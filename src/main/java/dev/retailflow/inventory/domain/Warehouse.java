package dev.retailflow.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "warehouses")
public class Warehouse {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Warehouse() {}

    private Warehouse(UUID id, String code, String name, Instant createdAt) {
        this.id = id;
        this.code = normalizeCode(code);
        this.name = requireText(name, "Warehouse name");
        this.active = true;
        this.createdAt = createdAt;
    }

    public static Warehouse create(String code, String name, Instant now) {
        return new Warehouse(UUID.randomUUID(), code, name, now);
    }

    private static String normalizeCode(String value) {
        return requireText(value, "Warehouse code").toUpperCase(Locale.ROOT);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new BusinessRuleViolation("invalid_warehouse", field + " must not be blank");
        }
        return value.trim();
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

