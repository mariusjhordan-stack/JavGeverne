package com.cronos.catalog.infrastructure.adapter.in.web;

import com.cronos.catalog.application.dto.PageResult;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

/** Keeps the JSON of paged answers exactly as the frontend already reads it (Spring's page format). */
final class Pages {

    private Pages() {}

    static <T> Page<T> of(PageResult<T> result) {
        return new PageImpl<>(result.content(), PageRequest.of(result.page(), result.size()), result.totalElements());
    }
}
