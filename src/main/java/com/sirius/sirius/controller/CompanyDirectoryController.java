package com.sirius.sirius.controller;

import com.sirius.sirius.dto.CompanyDirectoryDtos.*;
import com.sirius.sirius.service.CompanyDirectoryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import java.util.List;

@RestController @RequestMapping("/api/companies/{id}/directory") @RequiredArgsConstructor @Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST')")
public class CompanyDirectoryController {
    private final CompanyDirectoryService service;
    @GetMapping("/contacts") public List<Contact> contacts(@PathVariable @Positive Long id) { return service.contacts(id); }
    @PostMapping("/contacts") public Contact createContact(@PathVariable @Positive Long id,
            @RequestParam @Positive Long hotelId, @Valid @RequestBody ContactRequest r) { return service.saveContact(id, null, hotelId, r); }
    @PutMapping("/contacts/{contactId}") public Contact updateContact(@PathVariable @Positive Long id, @PathVariable @Positive Long contactId,
            @RequestParam @Positive Long hotelId, @Valid @RequestBody ContactRequest r) { return service.saveContact(id, contactId, hotelId, r); }
}
