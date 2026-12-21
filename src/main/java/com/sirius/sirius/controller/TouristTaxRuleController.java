package com.sirius.sirius.controller;
import com.sirius.sirius.dto.TouristTaxRuleDtos.*;
import com.sirius.sirius.service.billing.TouristTaxRuleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController @RequestMapping("/api/accounting/hotels/{hotelId}/tourist-tax-rules") @RequiredArgsConstructor @Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN')")
public class TouristTaxRuleController {
    private final TouristTaxRuleService service;
    @GetMapping public List<Response> list(@PathVariable @Positive Long hotelId) { return service.list(hotelId); }
    @PostMapping public Response create(@PathVariable @Positive Long hotelId, @Valid @RequestBody Request request) {
        return service.save(hotelId, null, request);
    }
    @PutMapping("/{id}") public Response update(@PathVariable @Positive Long hotelId, @PathVariable @Positive Long id,
                                                @Valid @RequestBody Request request) {
        return service.save(hotelId, id, request);
    }
}
