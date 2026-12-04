package com.sirius.sirius.web;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

class ApiPaginationTest {

    @Test
    void clampsPageSizeAndNegativePageToSafeBounds() {
        var pageable = ApiPagination.request(-2, 10_000);

        assertThat(pageable.getPageNumber()).isZero();
        assertThat(pageable.getPageSize()).isEqualTo(ApiPagination.MAX_SIZE);
        assertThat(pageable.getSort().getOrderFor("id").getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void enforcesMinimumPageSize() {
        assertThat(ApiPagination.request(3, 0).getPageSize()).isEqualTo(1);
    }
}
