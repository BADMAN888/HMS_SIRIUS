package com.sirius.sirius.controller;

import com.sirius.sirius.dto.TaxRateRequest;
import com.sirius.sirius.dto.TaxRateResponse;
import com.sirius.sirius.service.billing.TaxRateService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tax-rates")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN')")
public class TaxRateController {

    private final TaxRateService taxRateService;

    @PreAuthorize("@hotelAccess.canAccessHotel(#p0)")
    @GetMapping("/hotel/{hotelId}")
    public ResponseEntity<List<TaxRateResponse>> getByHotelId(@PathVariable @Positive Long hotelId) {
        return ResponseEntity.ok(taxRateService.getByHotelId(hotelId));
    }

    @PreAuthorize("@hotelAccess.canAccessHotel(#p0)")
    @GetMapping("/hotel/{hotelId}/active")
    public ResponseEntity<List<TaxRateResponse>> getActiveByHotelId(@PathVariable @Positive Long hotelId) {
        return ResponseEntity.ok(taxRateService.getActiveByHotelId(hotelId));
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessHotel(#p0.hotelId())")
    @PostMapping
    public ResponseEntity<TaxRateResponse> create(@Valid @RequestBody TaxRateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(taxRateService.create(request));
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessHotel(#p1.hotelId())")
    @PutMapping("/{id}")
    public ResponseEntity<TaxRateResponse> update(
            @PathVariable @Positive Long id,
            @Valid @RequestBody TaxRateRequest request
    ) {
        return ResponseEntity.ok(taxRateService.update(id, request));
    }

    @PatchMapping("/{id}/activate")
    public ResponseEntity<TaxRateResponse> activate(@PathVariable @Positive Long id) {
        return ResponseEntity.ok(taxRateService.activate(id));
    }

    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<TaxRateResponse> deactivate(@PathVariable @Positive Long id) {
        return ResponseEntity.ok(taxRateService.deactivate(id));
    }
}
