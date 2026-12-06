package com.sirius.sirius.service.auth;

import com.sirius.sirius.dto.AdminUserRequest;
import com.sirius.sirius.dto.AdminUserResponse;
import com.sirius.sirius.dto.AdminUserUpdateRequest;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.security.CurrentUser;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.enums.Permission;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.RefreshTokenRepository;
import com.sirius.sirius.store.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminUserService {

    private static final Set<Role> HOTEL_ROLES = EnumSet.of(Role.HOTEL_ADMIN, Role.MANAGER, Role.ACCOUNTANT, Role.RECEPTIONIST, Role.HOUSEKEEPING, Role.VIEWER);

    private final UserRepository userRepository;
    private final HotelRepository hotelRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserCredentialService userCredentialService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final CurrentUser currentUser;
    private final HotelAccessService hotelAccess;

    public AdminUserResponse createHotelUser(AdminUserRequest request) {
        UserEntity actor = requireUserManager();
        String email = normalizeEmail(request.email());
        if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw new ConflictException("Користувач із таким email вже існує");
        }

        HotelEntity hotel = resolveTargetHotel(request.hotelId(), actor);
        Role role = requireHotelRole(request.role());

        UserEntity user = new UserEntity();
        user.setFullName(request.fullName().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(role);
        user.setHotel(hotel);
        user.setEnabled(true);
        user.setPermissions(resolvePermissions(request.permissions(), role));
        return toResponse(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public List<AdminUserResponse> getUsers() {
        currentUser.requireAdmin("Потрібна авторизація", "Доступ лише для адміністратора");
        return userRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<AdminUserResponse> getHotelUsers(Long hotelId) {
        UserEntity actor = requireUserManager();
        HotelEntity hotel = resolveTargetHotel(hotelId, actor);
        return userRepository.findAllByHotel_Id(hotel.getId()).stream()
                .filter(user -> user.getRole() != Role.ADMIN)
                .map(this::toResponse)
                .toList();
    }

    public AdminUserResponse updateHotelUser(Long hotelId, Long userId, AdminUserUpdateRequest request) {
        UserEntity actor = requireUserManager();
        HotelEntity hotel = resolveTargetHotel(hotelId, actor);
        UserEntity target = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new NotFoundException("Користувача не знайдено"));
        ensureHotelUserTarget(target, hotel);

        String email = normalizeEmail(request.email());
        userRepository.findByEmailIgnoreCase(email)
                .filter(existing -> !existing.getId().equals(target.getId()))
                .ifPresent(existing -> { throw new ConflictException("Користувач із таким email вже існує"); });

        Role role = requireHotelRole(request.role());
        boolean enabled = Boolean.TRUE.equals(request.enabled());

        if (!enabled && actor.getId().equals(target.getId())) {
            throw new ConflictException("Не можна вимкнути власний обліковий запис");
        }
        if (target.isEnabled() && !enabled) {
            assertNotLastActiveHotelAdmin(target, hotel);
        }
        if (target.getRole() == Role.HOTEL_ADMIN && role != Role.HOTEL_ADMIN && target.isEnabled()) {
            assertNotLastActiveHotelAdmin(target, hotel);
        }

        target.setFullName(request.fullName().trim());
        target.setEmail(email);
        target.setRole(role);
        target.setEnabled(enabled);
        if (request.permissions() != null) {
            target.setPermissions(request.permissions().isEmpty()
                    ? EnumSet.noneOf(Permission.class)
                    : EnumSet.copyOf(request.permissions()));
        }
        userRepository.save(target);
        if (!enabled) {
            refreshTokenRepository.revokeAllActiveByUserId(target.getId());
        }
        return toResponse(target);
    }

    public AdminUserResponse assignHotel(Long userId, Long hotelId) {
        currentUser.requireAdmin("Потрібна авторизація", "Доступ лише для адміністратора");
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Користувача не знайдено"));
        if (user.getRole() == Role.ADMIN) {
            throw new ConflictException("Адміністратори мають глобальний доступ і не прив'язуються до одного готелю");
        }
        HotelEntity hotel = hotelRepository.findById(hotelId)
                .orElseThrow(() -> new NotFoundException("Готель не знайдено"));
        user.setHotel(hotel);
        return toResponse(user);
    }

    public void setEnabled(Long userId, boolean enabled) {
        UserEntity actor = requireUserManager();
        if (!enabled && actor.getId().equals(userId)) {
            throw new ConflictException("Не можна вимкнути власний обліковий запис");
        }

        UserEntity target = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new NotFoundException("Користувача не знайдено"));
        if (actor.getRole() != Role.ADMIN) {
            if (target.getHotel() == null || actor.getHotel() == null || !target.getHotel().getId().equals(actor.getHotel().getId())) {
                throw new ForbiddenException("Доступ лише до користувачів власного готелю");
            }
            if (target.getRole() == Role.ADMIN) {
                throw new ForbiddenException("Недостатньо прав для керування цим користувачем");
            }
        }

        if (!enabled && target.getRole() == Role.ADMIN && target.isEnabled()) {
            List<UserEntity> enabledAdmins = userRepository.findEnabledUsersByRoleForUpdate(Role.ADMIN);
            if (enabledAdmins.size() <= 1) {
                throw new ConflictException("Не можна вимкнути останнього активного адміністратора");
            }
        }
        if (!enabled && target.getRole() == Role.HOTEL_ADMIN && target.isEnabled() && target.getHotel() != null) {
            assertNotLastActiveHotelAdmin(target, target.getHotel());
        }

        target.setEnabled(enabled);
        userRepository.save(target);
        if (!enabled) refreshTokenRepository.revokeAllActiveByUserId(userId);
    }

    public void resetPassword(Long userId, String newPassword) {
        UserEntity actor = requireUserManager();
        UserEntity target = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new NotFoundException("Користувача не знайдено"));
        if (actor.getRole() != Role.ADMIN) {
            if (target.getHotel() == null || actor.getHotel() == null || !target.getHotel().getId().equals(actor.getHotel().getId())) {
                throw new ForbiddenException("Доступ лише до користувачів власного готелю");
            }
            if (target.getRole() == Role.ADMIN) {
                throw new ForbiddenException("Недостатньо прав для керування цим користувачем");
            }
        }
        userCredentialService.resetPassword(userId, newPassword);
    }

    private UserEntity requireUserManager() {
        UserEntity actor = currentUser.get("Потрібна авторизація");
        if (actor.getRole() != Role.ADMIN
                && actor.getRole() != Role.HOTEL_ADMIN
                && !hotelAccess.hasPermission(Permission.USERS_MANAGE)) {
            throw new ForbiddenException("Доступ лише для адміністратора");
        }
        return actor;
    }

    private HotelEntity resolveTargetHotel(Long hotelId, UserEntity actor) {
        if (hotelId == null) {
            throw new ConflictException("Потрібно вказати готель");
        }
        if (actor.getRole() != Role.ADMIN) {
            if (actor.getHotel() == null || !hotelId.equals(actor.getHotel().getId())) {
                throw new ForbiddenException("Доступ лише до власного готелю");
            }
        }
        return hotelRepository.findById(hotelId)
                .orElseThrow(() -> new NotFoundException("Готель не знайдено"));
    }

    private Role requireHotelRole(Role role) {
        if (role == null || !HOTEL_ROLES.contains(role)) {
            throw new ConflictException("Недопустима роль користувача готелю");
        }
        return role;
    }

    private void ensureHotelUserTarget(UserEntity target, HotelEntity hotel) {
        if (target.getRole() == Role.ADMIN) {
            throw new ForbiddenException("Недостатньо прав для керування цим користувачем");
        }
        if (target.getHotel() == null || !target.getHotel().getId().equals(hotel.getId())) {
            throw new ForbiddenException("Користувач не належить цьому готелю");
        }
    }

    private void assertNotLastActiveHotelAdmin(UserEntity target, HotelEntity hotel) {
        if (target.getRole() != Role.HOTEL_ADMIN) return;
        List<UserEntity> hotelAdmins = userRepository.findEnabledUsersByRoleAndHotelIdForUpdate(Role.HOTEL_ADMIN, hotel.getId());
        boolean isLast = hotelAdmins.stream().map(UserEntity::getId).anyMatch(id -> id.equals(target.getId())) && hotelAdmins.size() <= 1;
        if (isLast) {
            throw new ConflictException("Не можна вимкнути або понизити останнього активного адміністратора готелю");
        }
    }

    private String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    private Set<Permission> resolvePermissions(Set<Permission> requested, Role role) {
        if (requested != null) {
            return requested.isEmpty() ? EnumSet.noneOf(Permission.class) : EnumSet.copyOf(requested);
        }
        return Permission.defaultForRole(role);
    }

    private Set<Permission> effectivePermissions(UserEntity user) {
        if (user.getRole() == Role.ADMIN) {
            return EnumSet.allOf(Permission.class);
        }
        if (user.getPermissions() != null && !user.getPermissions().isEmpty()) {
            return EnumSet.copyOf(user.getPermissions());
        }
        return Permission.defaultForRole(user.getRole());
    }

    private AdminUserResponse toResponse(UserEntity user) {
        return new AdminUserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.getHotel() == null ? null : user.getHotel().getId(),
                user.isEnabled(),
                user.getLastLoginAt(),
                effectivePermissions(user)
        );
    }
}
