package com.sirius.sirius.controller;

import com.sirius.sirius.dto.AuditLogResponse;
import com.sirius.sirius.service.audit.AuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/audit")
@RequiredArgsConstructor
public class AuditLogController {
    private final AuditLogService auditLogService;

    @GetMapping
    @PreAuthorize("@hotelAccess.canViewAudit(#hotelId)")
    public List<AuditLogResponse> list(@RequestParam(required = false) Long hotelId,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "50") int size) {
        return auditLogService.list(hotelId, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200)))
                .map(e -> new AuditLogResponse(e.getId(), e.getOccurredAt(), e.getActorUserId(), e.getActorEmail(), e.getActorRole(),
                        e.getHotelId(), e.getAction(), e.getTargetType(), e.getTargetId(), e.getDetails(), e.getIpAddress()))
                .getContent();
    }
}