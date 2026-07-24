package dev.retailflow.inventory.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateWarehouseRequest(
        @NotBlank
                @Size(max = 32)
                @Pattern(regexp = "[A-Za-z0-9_-]+")
                String code,
        @NotBlank @Size(max = 160) String name) {}

