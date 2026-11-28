package dev.serebriakov.fintech.access.application;

import java.util.List;

public record PageResult<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public PageResult {
        items = List.copyOf(items);
    }

    public static <T> PageResult<T> of(
            List<T> items,
            int page,
            int size,
            long totalElements
    ) {
        long calculatedPages = totalElements == 0
                ? 0
                : ((totalElements - 1) / size) + 1;
        int totalPages = Math.toIntExact(calculatedPages);
        return new PageResult<>(items, page, size, totalElements, totalPages);
    }
}
