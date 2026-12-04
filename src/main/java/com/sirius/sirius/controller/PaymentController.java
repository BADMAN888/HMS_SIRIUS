
package com.sirius.sirius.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import com.sirius.sirius.dto.PaymentRefundRequest;
import com.sirius.sirius.dto.PaymentRequest;
import com.sirius.sirius.dto.PaymentResponse;
import com.sirius.sirius.service.billing.PaymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import com.sirius.sirius.web.ApiPagination;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST')")
public class PaymentController {

    private final PaymentService paymentService;

    @PreAuthorize("@hotelAccess.canAccessFolio(#p0.folioId())")
    @PostMapping
    public ResponseEntity<PaymentResponse> create(
            @Valid @RequestBody PaymentRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(paymentService.create(request));
    }

    @PreAuthorize("@hotelAccess.hasAssignedHotel()")
    @GetMapping
    public ResponseEntity<List<PaymentResponse>> getAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size
    ) {
        var result = paymentService.getAll(ApiPagination.request(page, size));
        return ResponseEntity.ok().header("X-Total-Count", Long.toString(result.getTotalElements()))
                .body(result.getContent());
    }

    @PreAuthorize("@hotelAccess.canAccessPayment(#p0)")
    @GetMapping("/{id}")
    public ResponseEntity<PaymentResponse> getById(
            @PathVariable @Positive Long id
    ) {
        return ResponseEntity.ok(paymentService.getById(id));
    }

    @PreAuthorize("@hotelAccess.canAccessFolio(#p0)")
    @GetMapping("/folio/{folioId}")
    public ResponseEntity<List<PaymentResponse>> getByFolioId(
            @PathVariable @Positive Long folioId
    ) {
        return ResponseEntity.ok(
                paymentService.getByFolioId(folioId)
        );
    }

    @PreAuthorize("@hotelAccess.canAccessPayment(#p0)")
    @PostMapping("/{id}/refund")
    public ResponseEntity<PaymentResponse> refund(
            @PathVariable @Positive Long id,
            @Valid @RequestBody PaymentRefundRequest request
    ) {
        return ResponseEntity.ok(
                paymentService.refund(id, request)
        );
    }
}
