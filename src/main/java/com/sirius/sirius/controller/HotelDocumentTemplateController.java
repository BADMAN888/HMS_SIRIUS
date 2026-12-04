package com.sirius.sirius.controller;

import com.sirius.sirius.dto.HotelDocumentTemplateRequest;
import com.sirius.sirius.dto.HotelDocumentTemplateResponse;
import com.sirius.sirius.service.hotel.HotelDocumentTemplateService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/hotels/{hotelId}/document-templates")
@RequiredArgsConstructor
@Validated
public class HotelDocumentTemplateController {

    private final HotelDocumentTemplateService templateService;

    @PreAuthorize("@hotelAccess.canManageHotelSettings(#p0)")
    @GetMapping
    public List<HotelDocumentTemplateResponse> getAll(@PathVariable @Positive Long hotelId) {
        return templateService.getAllByHotel(hotelId);
    }

    @PreAuthorize("@hotelAccess.canManageHotelSettings(#p0)")
    @PutMapping("/{templateKey}")
    public HotelDocumentTemplateResponse upsert(
            @PathVariable @Positive Long hotelId,
            @PathVariable String templateKey,
            @Valid @RequestBody HotelDocumentTemplateRequest request
    ) {
        return templateService.upsert(hotelId, templateKey, request);
    }

    @PreAuthorize("@hotelAccess.canManageHotelSettings(#p0)")
    @DeleteMapping("/{templateKey}")
    public HotelDocumentTemplateResponse resetToDefault(
            @PathVariable @Positive Long hotelId,
            @PathVariable String templateKey
    ) {
        return templateService.resetToDefault(hotelId, templateKey);
    }
}
