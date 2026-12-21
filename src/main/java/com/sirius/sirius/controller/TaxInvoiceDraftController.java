package com.sirius.sirius.controller;
import com.sirius.sirius.dto.TaxInvoiceDraftDtos.*;
import com.sirius.sirius.document.model.DocumentFormat;
import com.sirius.sirius.service.billing.TaxInvoiceDraftService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController @RequestMapping("/api/tax-invoice-drafts") @RequiredArgsConstructor @Validated
@PreAuthorize("hasAnyRole('ADMIN','HOTEL_ADMIN')")
public class TaxInvoiceDraftController {
    private final TaxInvoiceDraftService service;
    @GetMapping("/hotel/{id}/candidates") public List<Candidate> candidates(@PathVariable @Positive Long id){return service.candidates(id);}
    @GetMapping("/hotel/{id}") public List<Draft> list(@PathVariable @Positive Long id){return service.list(id);}
    @PostMapping public Draft create(@Valid @RequestBody Request request){return service.create(request);}
    @GetMapping("/{id}/file") public ResponseEntity<byte[]> file(@PathVariable @Positive Long id,
            @RequestParam(defaultValue="PDF") DocumentFormat format){
        var file=service.export(id,format);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"" + file.fileName() + "\"").body(file.content());
    }
}
