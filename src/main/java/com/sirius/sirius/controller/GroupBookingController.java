package com.sirius.sirius.controller;

import com.sirius.sirius.document.model.DocumentFormat;
import com.sirius.sirius.document.service.DocumentService;
import com.sirius.sirius.dto.*;
import com.sirius.sirius.service.reservation.GroupBookingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/group-bookings")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST')")
public class GroupBookingController {
    private final GroupBookingService service;
    private final DocumentService documentService;

    @PreAuthorize("@hotelAccess.hasAssignedHotel()")
    @PostMapping
    public ResponseEntity<GroupBookingResponse> create(@Valid @RequestBody GroupBookingCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessGroupBooking(#p0)")
    @PutMapping("/{id}")
    public ResponseEntity<GroupBookingResponse> update(
            @PathVariable @Positive Long id,
            @Valid @RequestBody GroupBookingUpdateRequest request) {
        return ResponseEntity.ok(service.update(id, request));
    }

    @PreAuthorize("@hotelAccess.hasAssignedHotel()")
    @GetMapping("/search")
    public ResponseEntity<GroupBookingPageResponse> search(
            @RequestParam(required = false) Long hotelId,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "false") boolean ended,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.search(hotelId, query, from, to, ended, page, size));
    }

    @PreAuthorize("@hotelAccess.hasAssignedHotel()")
    @GetMapping("/managers")
    public ResponseEntity<List<AdminUserResponse>> getManagers(@RequestParam(required = false) Long hotelId) {
        return ResponseEntity.ok(service.getManagers(hotelId));
    }

    @PreAuthorize("@hotelAccess.hasAssignedHotel()")
    @GetMapping("/available-rooms")
    public ResponseEntity<List<RoomResponse>> getAvailableRooms(
            @RequestParam(required = false) Long hotelId,
            @RequestParam @Positive Long categoryId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime checkIn,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime checkOut) {
        return ResponseEntity.ok(service.getAvailableRooms(hotelId, categoryId, checkIn, checkOut));
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessGroupBooking(#p0)")
    @GetMapping("/{id}")
    public ResponseEntity<GroupBookingResponse> get(@PathVariable @Positive Long id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessGroupBooking(#p0)")
    @PostMapping("/{id}/reservations")
    public ResponseEntity<GroupBookingResponse> addReservations(
            @PathVariable @Positive Long id,
            @Valid @RequestBody GroupBookingAddReservationsRequest request) {
        return ResponseEntity.ok(service.addReservations(id, request));
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessGroupBooking(#p0)")
    @PostMapping("/{id}/cancel")
    public ResponseEntity<GroupBookingResponse> cancel(
            @PathVariable @Positive Long id,
            @RequestBody(required = false) GroupBookingCancelRequest request) {
        return ResponseEntity.ok(service.cancel(id, request != null ? request.reason() : null));
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessGroupBooking(#p0)")
    @PostMapping("/{id}/close")
    public ResponseEntity<GroupBookingResponse> close(@PathVariable @Positive Long id) {
        return ResponseEntity.ok(service.close(id));
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessGroupBooking(#p0)")
    @GetMapping("/{id}/folios")
    public ResponseEntity<List<FolioResponse>> getGroupFolios(@PathVariable @Positive Long id) {
        return ResponseEntity.ok(service.getGroupFolios(id));
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessGroupBooking(#p0)")
    @PostMapping("/{id}/folios")
    public ResponseEntity<FolioResponse> createGroupFolio(@PathVariable @Positive Long id) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createGroupFolio(id));
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessGroupBooking(#p0)")
    @PostMapping("/{id}/folios/consolidate")
    public ResponseEntity<FolioResponse> consolidateFolios(
            @PathVariable @Positive Long id,
            @Valid @RequestBody GroupFolioConsolidateRequest request) {
        return ResponseEntity.ok(service.consolidateFolios(id, request));
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessGroupBooking(#p0)")
    @GetMapping("/{id}/accruals")
    public ResponseEntity<List<GroupAccrualItemResponse>> getGroupAccruals(@PathVariable @Positive Long id) {
        return ResponseEntity.ok(service.getGroupAccruals(id));
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessGroupBooking(#p0)")
    @PostMapping("/{id}/accrual-transfers")
    public ResponseEntity<GroupBookingResponse> transferAccruals(
            @PathVariable @Positive Long id,
            @Valid @RequestBody GroupAccrualTransferRequest request) {
        return ResponseEntity.ok(service.transferAccruals(id, request));
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessGroupBooking(#p0)")
    @GetMapping("/{id}/confirmation")
    public ResponseEntity<byte[]> getConfirmation(
            @PathVariable @Positive Long id,
            @RequestParam(defaultValue = "PDF") DocumentFormat format) {
        return documentResponse(documentService.generateGroupConfirmation(id, format), false);
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessGroupBooking(#p0)")
    @GetMapping("/{id}/confirmation/preview")
    public ResponseEntity<byte[]> getConfirmationPreview(@PathVariable @Positive Long id) {
        return documentResponse(documentService.generateGroupConfirmationPreview(id), true);
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessGroupBooking(#p0)")
    @GetMapping("/{id}/cancellation")
    public ResponseEntity<byte[]> getCancellation(
            @PathVariable @Positive Long id,
            @RequestParam(defaultValue = "PDF") DocumentFormat format) {
        return documentResponse(documentService.generateGroupCancellation(id, format), false);
    }

    @PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST') and @hotelAccess.canAccessGroupBooking(#p0)")
    @GetMapping("/{id}/cancellation/preview")
    public ResponseEntity<byte[]> getCancellationPreview(@PathVariable @Positive Long id) {
        return documentResponse(documentService.generateGroupCancellationPreview(id), true);
    }

    private ResponseEntity<byte[]> documentResponse(
            com.sirius.sirius.document.dto.GeneratedDocument document, boolean inline) {
        String disposition = inline ? "inline" : "attachment";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(document.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        disposition + "; filename=\"" + document.fileName() + "\"")
                .body(document.content());
    }
}
