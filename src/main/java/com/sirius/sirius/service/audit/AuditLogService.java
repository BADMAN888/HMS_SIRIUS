package com.sirius.sirius.service.audit;

import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.security.CurrentUser;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.AuditLogEntity;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.repository.AuditLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AuditLogService {
    private final AuditLogRepository auditLogRepository;
    private final CurrentUser currentUser;
    private final Clock clock;
    private final HotelAccessService hotelAccess;

    @Transactional
    public void record(String action, String targetType, String targetId, String details, Long hotelId) {
        UserEntity actor = currentUser.getOrNull();
        AuditLogEntity entity = new AuditLogEntity();
        entity.setOccurredAt(Instant.now(clock));
        if (actor != null) {
            entity.setActorUserId(actor.getId());
            entity.setActorEmail(actor.getEmail());
            entity.setActorRole(actor.getRole() == null ? null : actor.getRole().name());
            if (hotelId == null && actor.getHotel() != null) hotelId = actor.getHotel().getId();
        }
        entity.setHotelId(hotelId);
        entity.setAction(action);
        entity.setTargetType(targetType);
        entity.setTargetId(targetId);
        entity.setDetails(details);
        entity.setIpAddress(currentIp());
        auditLogRepository.save(entity);
    }

    @Transactional(readOnly = true)
    public Page<AuditLogEntity> list(Long hotelId, Pageable pageable) {
        if (!hotelAccess.canViewAudit(hotelId)) {
            throw new ForbiddenException("No access to audit logs");
        }
        if (hotelId == null) return auditLogRepository.findAllByOrderByOccurredAtDesc(pageable);
        return auditLogRepository.findAllByHotelIdOrderByOccurredAtDesc(hotelId, pageable);
    }

    private String currentIp() {
        var attrs = RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof ServletRequestAttributes sra)) return null;
        HttpServletRequest request = sra.getRequest();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        return request.getRemoteAddr();
    }
}