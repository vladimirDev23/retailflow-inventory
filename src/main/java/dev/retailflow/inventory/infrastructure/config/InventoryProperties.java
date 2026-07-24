package dev.retailflow.inventory.infrastructure.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("retailflow")
public record InventoryProperties(
        @Valid @NotNull Security security,
        @Valid @NotNull Outbox outbox,
        @Valid @NotNull Reservations reservations) {

    public record Security(
            @NotBlank String issuer,
            @NotBlank String jwtSecret,
            @NotNull Duration tokenTtl,
            @NotNull Map<String, String> users) {

        @AssertTrue(message = "JWT secret must contain at least 32 characters")
        public boolean isJwtSecretLongEnough() {
            return jwtSecret != null && jwtSecret.length() >= 32;
        }
    }

    public record Outbox(
            @NotBlank String topic,
            @Positive int batchSize,
            @NotNull Duration fixedDelay,
            boolean enabled) {}

    public record Reservations(
            @NotNull Duration defaultTtl,
            @NotNull Duration maxTtl,
            @NotNull Duration expiryCheckDelay) {

        @AssertTrue(message = "Default reservation TTL must not exceed maximum TTL")
        public boolean isTtlRangeValid() {
            return defaultTtl != null
                    && maxTtl != null
                    && !defaultTtl.isNegative()
                    && !defaultTtl.isZero()
                    && defaultTtl.compareTo(maxTtl) <= 0;
        }
    }
}

