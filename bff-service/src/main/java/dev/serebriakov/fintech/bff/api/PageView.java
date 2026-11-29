package dev.serebriakov.fintech.bff.api;

import java.util.List;

public record PageView<T>(
        List<T> items,
        int page,
        int size,
        int totalElements,
        int totalPages
) {
    public PageView {
        items = List.copyOf(items);
    }
}
