package dev.retailflow.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "products")
public class Product {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 64)
    private String sku;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Product() {}

    private Product(UUID id, String sku, String name, Instant createdAt) {
        this.id = id;
        this.sku = normalizeSku(sku);
        this.name = requireText(name, "Product name");
        this.active = true;
        this.createdAt = createdAt;
    }

    public static Product create(String sku, String name, Instant now) {
        return new Product(UUID.randomUUID(), sku, name, now);
    }

    private static String normalizeSku(String value) {
        return requireText(value, "SKU").toUpperCase(Locale.ROOT);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new BusinessRuleViolation("invalid_product", field + " must not be blank");
        }
        return value.trim();
    }

    public UUID getId() {
        return id;
    }

    public String getSku() {
        return sku;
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

