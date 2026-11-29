package dev.serebriakov.fintech.audit.application;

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
        long pages = totalElements == 0
                ? 0
                : ((totalElements - 1) / size) + 1;
        return new PageResult<>(
                items,
                page,
                size,
                totalElements,
                Math.toIntExact(pages)
        );
    }
}
