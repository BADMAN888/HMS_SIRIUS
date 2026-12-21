package com.sirius.sirius.controller;

import com.sirius.sirius.dto.BankAccountRequest;
import com.sirius.sirius.dto.BankAccountResponse;
import com.sirius.sirius.service.LegalEntityBankAccountService;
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
@RequestMapping("/api/legal-entities/{entityId}/bank-accounts")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN')")
public class LegalEntityBankAccountController {
    private final LegalEntityBankAccountService service;

    @GetMapping
    public List<BankAccountResponse> list(@PathVariable @Positive Long entityId) {
        return service.list(entityId);
    }

    @PostMapping
    public ResponseEntity<BankAccountResponse> create(@PathVariable @Positive Long entityId,
                                                       @Valid @RequestBody BankAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(entityId, request));
    }

    @PutMapping("/{id}")
    public BankAccountResponse update(@PathVariable @Positive Long entityId, @PathVariable @Positive Long id,
                                      @Valid @RequestBody BankAccountRequest request) {
        return service.update(entityId, id, request);
    }
}
