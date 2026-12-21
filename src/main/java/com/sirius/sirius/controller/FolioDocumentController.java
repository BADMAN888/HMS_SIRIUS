package com.sirius.sirius.controller;

import com.sirius.sirius.document.model.DocumentFormat;
import com.sirius.sirius.dto.*;
import com.sirius.sirius.service.billing.FolioDocumentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/folio-documents")
@RequiredArgsConstructor
@Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN','RECEPTIONIST')")
public class FolioDocumentController {
    private final FolioDocumentService service;
    @GetMapping("/hotel/{hotelId}")
    public List<FolioDocumentResponse> list(@PathVariable @Positive Long hotelId) { return service.list(hotelId); }
    @PostMapping
    public ResponseEntity<FolioDocumentResponse> issue(@Valid @RequestBody FolioDocumentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.issue(request));
    }
    @PostMapping("/{id}/void")
    public FolioDocumentResponse voidDocument(@PathVariable @Positive Long id,
                                               @Valid @RequestBody VoidFolioDocumentRequest request) {
        return service.voidDocument(id, request.reason());
    }
    @GetMapping("/{id}/file")
    public ResponseEntity<byte[]> file(@PathVariable @Positive Long id, @RequestParam(defaultValue = "PDF") DocumentFormat format) {
        var file = service.generate(id, format);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.fileName() + "\"")
                .body(file.content());
    }
}
