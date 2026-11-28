package com.duty.manager.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/** Body of every list endpoint. {@code page} starts at 0. */
public record PageResponse<T>(List<T> items, int page, int pageSize, long totalItems, int totalPages) {

    public static final int DEFAULT_PAGE_SIZE = 50;
    public static final int MAX_PAGE_SIZE = 200;

    public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    public static <T> PageResponse<T> empty(int page, int pageSize) {
        return new PageResponse<>(List.of(), page, pageSize, 0, 0);
    }
}
