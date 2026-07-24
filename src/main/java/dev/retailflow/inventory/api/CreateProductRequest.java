package dev.retailflow.inventory.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateProductRequest(
        @NotBlank
                @Size(max = 64)
                @Pattern(regexp = "[A-Za-z0-9._-]+")
                String sku,
        @NotBlank @Size(max = 200) String name) {}

