package com.sirius.sirius.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public final class ApiPagination {
    public static final int DEFAULT_SIZE = 100;
    public static final int MAX_SIZE = 200;

    private ApiPagination() {}

    public static Pageable request(int page, int size) {
        return PageRequest.of(Math.max(0, page), Math.clamp(size, 1, MAX_SIZE),
                Sort.by(Sort.Direction.DESC, "id"));
    }
}
