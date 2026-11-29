package com.cronos.catalog.application.dto;

import java.util.List;
import java.util.function.Function;

/** One page of results, without depending on Spring Data's Page. */
public record PageResult<T>(List<T> content, int page, int size, long totalElements) {

    public <R> PageResult<R> map(Function<T, R> mapper) {
        return new PageResult<>(content.stream().map(mapper).toList(), page, size, totalElements);
    }
}
