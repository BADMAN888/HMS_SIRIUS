package com.sirius.sirius.controller;

import com.sirius.sirius.dto.*;
import com.sirius.sirius.service.billing.PriceListService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN')")
public class PriceListController {

    private final PriceListService priceListService;

    @PreAuthorize("@hotelAccess.canAccessHotel(#p0)")
    @GetMapping("/price-lists/hotel/{hotelId}")
    public List<PriceListResponse> getAllByHotel(@PathVariable @Positive Long hotelId) {
        return priceListService.getAllByHotel(hotelId);
    }

    @PreAuthorize("@hotelAccess.canAccessPriceList(#p0)")
    @GetMapping("/price-lists/{id}")
    public PriceListResponse getById(@PathVariable @Positive Long id) {
        return priceListService.getById(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessHotel(#p0.hotelId())")
    @PostMapping("/price-lists")
    @ResponseStatus(HttpStatus.CREATED)
    public PriceListResponse create(@Valid @RequestBody PriceListRequest request) {
        return priceListService.create(request);
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessPriceList(#p0)")
    @PutMapping("/price-lists/{id}")
    public PriceListResponse update(
            @PathVariable @Positive Long id,
            @Valid @RequestBody PriceListRequest request
    ) {
        return priceListService.update(id, request);
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessPriceList(#p0)")
    @DeleteMapping("/price-lists/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable @Positive Long id) {
        priceListService.deactivate(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessPriceList(#p0)")
    @PutMapping("/price-lists/{id}/items")
    public PriceListItemResponse upsertItem(
            @PathVariable @Positive Long id,
            @Valid @RequestBody PriceListItemRequest request
    ) {
        return priceListService.upsertItem(id, request);
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessPriceList(#p0)")
    @PutMapping("/price-lists/{id}/items/bulk")
    public PriceListResponse bulkUpdateItems(
            @PathVariable @Positive Long id,
            @Valid @RequestBody BulkPriceListItemsRequest request
    ) {
        return priceListService.bulkUpdateItems(id, request);
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessPriceList(#p0)")
    @DeleteMapping("/price-lists/{id}/items/{facilityId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeItem(
            @PathVariable @Positive Long id,
            @PathVariable @Positive Long facilityId
    ) {
        priceListService.removeItem(id, facilityId);
    }

    @PreAuthorize("@hotelAccess.canAccessHotel(#p0)")
    @GetMapping("/price-lists/hotel/{hotelId}/calendar")
    public RateCalendarResponse getCalendar(
            @PathVariable @Positive Long hotelId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return priceListService.getCalendar(hotelId, from, to);
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessPriceList(#p0)")
    @PostMapping("/price-lists/{id}/clone")
    @ResponseStatus(HttpStatus.CREATED)
    public PriceListResponse clonePriceList(
            @PathVariable @Positive Long id,
            @Valid @RequestBody ClonePriceListRequest request
    ) {
        return priceListService.clonePriceList(id, request);
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessPriceList(#p0)")
    @PostMapping("/price-lists/{id}/adjust-prices")
    public PriceListResponse adjustPrices(
            @PathVariable @Positive Long id,
            @Valid @RequestBody AdjustPriceListRequest request
    ) {
        return priceListService.adjustPrices(id, request);
    }

    @PreAuthorize("@hotelAccess.canAccessRate(#p0)")
    @GetMapping("/rates/{rateId}/price-lists")
    public List<RatePriceListResponse> getRateAssignments(@PathVariable @Positive Long rateId) {
        return priceListService.getRateAssignments(rateId);
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessRate(#p0) and @hotelAccess.canAccessPriceList(#p1.priceListId())")
    @PostMapping("/rates/{rateId}/price-lists")
    @ResponseStatus(HttpStatus.CREATED)
    public RatePriceListResponse assignToRate(
            @PathVariable @Positive Long rateId,
            @Valid @RequestBody RatePriceListRequest request
    ) {
        return priceListService.assignToRate(rateId, request);
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessRate(#p0)")
    @DeleteMapping("/rates/{rateId}/price-lists/{assignmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeRateAssignment(
            @PathVariable @Positive Long rateId,
            @PathVariable @Positive Long assignmentId
    ) {
        priceListService.removeRateAssignment(rateId, assignmentId);
    }
}
