package dev.retailflow.inventory.application.model;

import java.util.List;
import org.springframework.data.domain.Page;

public record PageResult<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public static <T> PageResult<T> from(Page<T> source) {
        return new PageResult<>(
                source.getContent(),
                source.getNumber(),
                source.getSize(),
                source.getTotalElements(),
                source.getTotalPages());
    }
}

