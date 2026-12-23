package com.sirius.sirius.controller;

import com.sirius.sirius.dto.CompanyFinanceDtos.*;
import com.sirius.sirius.service.billing.CompanyFinanceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/companies/{companyId}/hotels/{hotelId}") @RequiredArgsConstructor @Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST')")
public class CompanyFinanceController {
    private final CompanyFinanceService service;
    @GetMapping("/settings") public Settings settings(@PathVariable @Positive Long companyId, @PathVariable @Positive Long hotelId) {
        return service.settings(companyId, hotelId);
    }
    @PutMapping("/settings") public Settings save(@PathVariable @Positive Long companyId, @PathVariable @Positive Long hotelId,
                                                 @Valid @RequestBody SettingsRequest request) {
        return service.save(companyId, hotelId, request);
    }
    @PostMapping("/folio") public Long open(@PathVariable @Positive Long companyId, @PathVariable @Positive Long hotelId) {
        return service.open(companyId, hotelId);
    }
    @GetMapping("/bookings") public Page<Booking> bookings(@PathVariable @Positive Long companyId, @PathVariable @Positive Long hotelId,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="50") int size) {
        return service.bookings(companyId, hotelId, PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)),
                Sort.by(Sort.Direction.DESC, "checkIn", "id")));
    }
    @GetMapping("/folios") public List<Account> accounts(@PathVariable @Positive Long companyId, @PathVariable @Positive Long hotelId) {
        return service.accounts(companyId, hotelId);
    }
    @GetMapping("/groups") public List<Group> groups(@PathVariable @Positive Long companyId, @PathVariable @Positive Long hotelId) {
        return service.groups(companyId, hotelId);
    }
    @GetMapping("/charges") public Page<Charge> charges(@PathVariable @Positive Long companyId, @PathVariable @Positive Long hotelId,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="50") int size) {
        return service.charges(companyId, hotelId, PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)),
                Sort.by(Sort.Direction.DESC, "serviceDate", "id")));
    }
    @GetMapping("/transfers") public List<Transfer> transfers(@PathVariable @Positive Long companyId, @PathVariable @Positive Long hotelId) {
        return service.transferHistory(companyId, hotelId);
    }
    @PostMapping("/transfers") public void transfer(@PathVariable @Positive Long companyId, @PathVariable @Positive Long hotelId,
                                                     @Valid @RequestBody TransferRequest request) {
        service.transfer(companyId, hotelId, request.accrualIds(), false);
    }
    @PostMapping("/transfers/return") public void restore(@PathVariable @Positive Long companyId, @PathVariable @Positive Long hotelId,
                                                          @Valid @RequestBody TransferRequest request) {
        service.transfer(companyId, hotelId, request.accrualIds(), true);
    }
    @GetMapping("/history") public List<History> history(@PathVariable @Positive Long companyId, @PathVariable @Positive Long hotelId) {
        return service.history(companyId, hotelId);
    }
}
