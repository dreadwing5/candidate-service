package com.example.candidates.api;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * Stable JSON shape for paged results. Serializing Spring's {@code Page} directly would tie the
 * public API to framework internals.
 */
public record PageResponse<T>(
        List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
