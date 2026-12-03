package com.sirius.sirius.service.auth;

import com.sirius.sirius.dto.UserInvitationAcceptRequest;
import com.sirius.sirius.dto.UserInvitationRequest;
import com.sirius.sirius.dto.UserInvitationResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.security.CurrentUser;
import com.sirius.sirius.service.audit.AuditLogService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.UserInvitationEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.UserInvitationRepository;
import com.sirius.sirius.store.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class UserInvitationService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<Role> HOTEL_ROLES = EnumSet.of(Role.HOTEL_ADMIN, Role.MANAGER, Role.ACCOUNTANT, Role.RECEPTIONIST, Role.HOUSEKEEPING, Role.VIEWER);

    private final UserInvitationRepository invitations;
    private final UserRepository users;
    private final HotelRepository hotels;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUser currentUser;
    private final AuditLogService auditLogService;
    private final Clock clock;

    @Value("${app.invite.accept-base-url:}")
    private String acceptBaseUrl;

    @Transactional
    public UserInvitationResponse invite(Long hotelId, UserInvitationRequest request) {
        UserEntity actor = currentUser.requireUserManager("Потрібна авторизація", "Доступ лише для адміністратора");
        if (actor.getRole() != Role.ADMIN && (actor.getHotel() == null || !actor.getHotel().getId().equals(hotelId))) {
            throw new ForbiddenException("Доступ лише до власного готелю");
        }
        if (request.role() == null || !HOTEL_ROLES.contains(request.role())) {
            throw new ValidationException("Недопустима роль для запрошення");
        }
        HotelEntity hotel = hotels.findById(hotelId).orElseThrow(() -> new NotFoundException("Готель не знайдено"));
        String email = normalize(request.email());
        if (users.findByEmailIgnoreCase(email).isPresent()) {
            throw new ConflictException("Користувач із таким email вже існує");
        }

        String rawToken = generateToken();
        UserInvitationEntity entity = new UserInvitationEntity();
        entity.setHotel(hotel);
        entity.setEmail(email);
        entity.setFullName(request.fullName().trim());
        entity.setRole(request.role());
        entity.setTokenHash(RefreshTokenService.hashToken(rawToken));
        entity.setInvitedBy(actor);
        entity.setCreatedAt(Instant.now(clock));
        entity.setExpiresAt(Instant.now(clock).plus(Duration.ofDays(3)));
        invitations.save(entity);

        auditLogService.record("USER_INVITED", "UserInvitation", String.valueOf(entity.getId()),
                "email=" + email + ", role=" + request.role(), hotelId);
        return toResponse(entity, rawToken);
    }

    @Transactional(readOnly = true)
    public List<UserInvitationResponse> list(Long hotelId) {
        return invitations.findAllByHotelIdOrderByCreatedAtDesc(hotelId).stream()
                .map(i -> toResponse(i, null)).toList();
    }

    @Transactional
    public void accept(UserInvitationAcceptRequest request) {
        UserInvitationEntity inv = invitations.findByTokenHash(RefreshTokenService.hashToken(request.token()))
                .orElseThrow(() -> new NotFoundException("Запрошення не знайдено або недійсне"));
        Instant now = Instant.now(clock);
        if (inv.getRevokedAt() != null || inv.getAcceptedAt() != null || !inv.getExpiresAt().isAfter(now)) {
            throw new ConflictException("Запрошення недійсне або прострочене");
        }
        String email = normalize(inv.getEmail());
        if (users.findByEmailIgnoreCase(email).isPresent()) {
            throw new ConflictException("Користувач із таким email вже існує");
        }
        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setFullName(inv.getFullName());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(inv.getRole());
        user.setHotel(inv.getHotel());
        user.setEnabled(true);
        users.save(user);
        inv.setAcceptedAt(now);
        invitations.save(inv);
        auditLogService.record("USER_INVITE_ACCEPTED", "User", String.valueOf(user.getId()), "email=" + email, inv.getHotel().getId());
    }

    private UserInvitationResponse toResponse(UserInvitationEntity i, String rawToken) {
        String link = null;
        if (rawToken != null && acceptBaseUrl != null && !acceptBaseUrl.isBlank()) {
            link = acceptBaseUrl + (acceptBaseUrl.contains("?") ? "&" : "?") + "inviteToken=" + rawToken;
        }
        return new UserInvitationResponse(i.getId(), i.getHotel().getId(), i.getFullName(), i.getEmail(), i.getRole(),
                i.getCreatedAt(), i.getExpiresAt(), i.getAcceptedAt(), i.getRevokedAt(), link);
    }

    private String normalize(String email) { return email == null ? null : email.trim().toLowerCase(Locale.ROOT); }

    private String generateToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}