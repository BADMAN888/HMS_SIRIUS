
package com.sirius.sirius.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import com.sirius.sirius.dto.FacilityRequest;
import com.sirius.sirius.dto.FacilityResponse;
import com.sirius.sirius.service.billing.FacilityService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/facilities")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN')")
public class FacilityController {

    private final FacilityService facilityService;

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessHotel(#p0.hotelId())")
    @PostMapping
    public ResponseEntity<FacilityResponse> create(
            @Valid @RequestBody FacilityRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(facilityService.create(request));
    }

    @PreAuthorize("@hotelAccess.canAccessFacility(#p0)")
    @GetMapping("/{id}")
    public ResponseEntity<FacilityResponse> getById(
            @PathVariable @Positive Long id
    ) {
        return ResponseEntity.ok(facilityService.getById(id));
    }

    @PreAuthorize("@hotelAccess.canAccessHotel(#p0)")
    @GetMapping("/hotel/{hotelId}")
    public ResponseEntity<List<FacilityResponse>> getAllByHotelId(
            @PathVariable @Positive Long hotelId
    ) {
        return ResponseEntity.ok(
                facilityService.getAllByHotelId(hotelId)
        );
    }

    @PreAuthorize("@hotelAccess.canAccessHotel(#p0)")
    @GetMapping("/hotel/{hotelId}/active")
    public ResponseEntity<List<FacilityResponse>> getActiveByHotelId(
            @PathVariable @Positive Long hotelId
    ) {
        return ResponseEntity.ok(
                facilityService.getActiveByHotelId(hotelId)
        );
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessFacility(#p0) and @hotelAccess.canAccessHotel(#p1.hotelId())")
    @PutMapping("/{id}")
    public ResponseEntity<FacilityResponse> update(
            @PathVariable @Positive Long id,
            @Valid @RequestBody FacilityRequest request
    ) {
        return ResponseEntity.ok(
                facilityService.update(id, request)
        );
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN') and @hotelAccess.canAccessFacility(#p0)")
    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<Void> deactivate(
            @PathVariable @Positive Long id
    ) {
        facilityService.deactivate(id);
        return ResponseEntity.noContent().build();
    }
}
