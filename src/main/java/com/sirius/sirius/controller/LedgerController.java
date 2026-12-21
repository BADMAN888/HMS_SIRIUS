package com.sirius.sirius.controller;

import com.sirius.sirius.dto.LedgerDtos.*;
import com.sirius.sirius.dto.VoidFolioDocumentRequest;
import com.sirius.sirius.service.billing.LedgerService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

@RestController @RequestMapping("/api/accounting") @RequiredArgsConstructor @Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN')")
public class LedgerController {
    private final LedgerService ledger;
    @GetMapping("/hotels/{hotelId}/entities/{entityId}/accounts")
    public List<Account> accounts(@PathVariable @Positive Long hotelId, @PathVariable @Positive Long entityId) {
        return ledger.accounts(hotelId, entityId);
    }
    @PostMapping("/hotels/{hotelId}/entities/{entityId}/accounts")
    public Account createAccount(@PathVariable @Positive Long hotelId, @PathVariable @Positive Long entityId,
                                 @Valid @RequestBody AccountRequest request) {
        return ledger.createAccount(hotelId, entityId, request);
    }
    @PutMapping("/hotels/{hotelId}/entities/{entityId}/accounts/{id}")
    public Account updateAccount(@PathVariable @Positive Long hotelId, @PathVariable @Positive Long entityId,
                                 @PathVariable @Positive Long id, @Valid @RequestBody AccountRequest request) {
        return ledger.updateAccount(hotelId, entityId, id, request);
    }
    @GetMapping("/hotels/{hotelId}/entities/{entityId}/settings")
    public Settings settings(@PathVariable @Positive Long hotelId, @PathVariable @Positive Long entityId) {
        return ledger.settings(hotelId, entityId);
    }
    @PutMapping("/hotels/{hotelId}/entities/{entityId}/settings")
    public Settings settings(@PathVariable @Positive Long hotelId, @PathVariable @Positive Long entityId,
                             @Valid @RequestBody SettingsRequest request) {
        return ledger.saveSettings(hotelId, entityId, request);
    }
    @GetMapping("/hotels/{hotelId}/journal")
    public List<Entry> journal(@PathVariable @Positive Long hotelId) { return ledger.journal(hotelId); }
    @PostMapping("/hotels/{hotelId}/journal")
    public Entry post(@PathVariable @Positive Long hotelId, @Valid @RequestBody EntryRequest request) {
        return ledger.post(hotelId, request);
    }
    @PostMapping("/journal/{id}/reverse")
    public Entry reverse(@PathVariable @Positive Long id, @Valid @RequestBody VoidFolioDocumentRequest request) {
        return ledger.reverse(id, request.reason());
    }
    @PostMapping("/documents/{id}/post")
    public Entry postDocument(@PathVariable @Positive Long id) { return ledger.postExistingDocument(id); }
    @GetMapping("/hotels/{hotelId}/entities/{entityId}/balance")
    public List<Balance> balance(@PathVariable @Positive Long hotelId, @PathVariable @Positive Long entityId,
                                 @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        return ledger.trialBalance(hotelId, entityId, from, to);
    }
}
