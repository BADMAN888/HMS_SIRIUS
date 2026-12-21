package com.sirius.sirius.controller;

import com.sirius.sirius.dto.AdjustPriceListRequest;
import com.sirius.sirius.dto.ClonePriceListRequest;
import com.sirius.sirius.dto.PriceListItemRequest;
import com.sirius.sirius.dto.PriceListRequest;
import com.sirius.sirius.dto.RatePriceListRequest;
import com.sirius.sirius.service.billing.PriceListService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class PriceListValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setup() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
        // sanity: controller bean can be constructed with mocked service (no security context needed)
        new PriceListController(mock(PriceListService.class));
    }

    @Test
    void createDoesNotRequireBasePrice() {
        assertThat(validator.validate(new PriceListRequest(1L, "Літній", null, "UAH", true))).isEmpty();
    }

    @Test
    void createRejectsInvalidCurrencyAndMissingHotel() {
        PriceListRequest req = new PriceListRequest(null, "  ", "d", "UA", true);
        Set<ConstraintViolation<PriceListRequest>> violations = validator.validate(req);
        assertThat(violations).extracting(v -> v.getPropertyPath().toString())
                .contains("hotelId", "name", "currency");
    }

    @Test
    void assignRejectsInvalidDaysAndDateRange() {
        RatePriceListRequest req = new RatePriceListRequest(
                1L,
                LocalDate.of(2026, 7, 10),
                LocalDate.of(2026, 7, 1),
                0,
                List.of(0, 8, 2, 2)
        );
        Set<ConstraintViolation<RatePriceListRequest>> violations = validator.validate(req);
        assertThat(violations).isNotEmpty();
        assertThat(violations).anyMatch(v -> v.getMessage().contains("validFrom") || v.getPropertyPath().toString().contains("daysOfWeek") || v.getMessage().contains("duplicates"));
    }

    @Test
    void adjustRejectsMissingTargetAndAdjustment() {
        AdjustPriceListRequest req = new AdjustPriceListRequest(null, null, null, false, false);
        Set<ConstraintViolation<AdjustPriceListRequest>> violations = validator.validate(req);
        assertThat(violations).hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void cloneRejectsOutOfRangeDelta() {
        ClonePriceListRequest req = new ClonePriceListRequest("Copy", new BigDecimal("1001"), null, 0);
        Set<ConstraintViolation<ClonePriceListRequest>> violations = validator.validate(req);
        assertThat(violations).extracting(v -> v.getPropertyPath().toString())
                .contains("percentDelta", "roundTo");
    }

    @Test
    void itemRejectsNegativeOrOversizedPrice() {
        PriceListItemRequest req = new PriceListItemRequest(1L, new BigDecimal("-1"));
        Set<ConstraintViolation<PriceListItemRequest>> violations = validator.validate(req);
        assertThat(violations).extracting(v -> v.getPropertyPath().toString()).contains("price");
    }
}
