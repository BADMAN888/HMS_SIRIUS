
package com.sirius.sirius.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import com.sirius.sirius.dto.ReservationFinancialCorrectionRequest;
import com.sirius.sirius.dto.ReservationFinancialCorrectionResponse;
import com.sirius.sirius.service.reservation.ReservationFinancialCorrectionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/reservation-financial-corrections")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST')")
public class ReservationFinancialCorrectionController {

    private final ReservationFinancialCorrectionService correctionService;

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessAccrual(#p0.accrualId())")
    @PostMapping
    public ResponseEntity<ReservationFinancialCorrectionResponse> correct(
            @Valid @RequestBody ReservationFinancialCorrectionRequest request
    ) {
        return ResponseEntity.ok(
                correctionService.correct(request)
        );
    }
}
