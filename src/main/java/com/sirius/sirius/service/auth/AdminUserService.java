package com.sirius.sirius.service.auth;

import com.sirius.sirius.dto.AdminUserRequest;
import com.sirius.sirius.dto.AdminUserResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.security.CurrentUser;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.RefreshTokenRepository;
import com.sirius.sirius.store.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminUserService {

    private final UserRepository userRepository;
    private final HotelRepository hotelRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserCredentialService userCredentialService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final CurrentUser currentUser;

    public AdminUserResponse createHotelUser(AdminUserRequest request) {
        currentUser.requireAdmin("Потрібна авторизація", "Доступ лише для адміністратора");
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
            throw new ConflictException("Користувач із таким email вже існує");
        }
        HotelEntity hotel = hotelRepository.findById(request.hotelId())
                .orElseThrow(() -> new NotFoundException("Готель не знайдено"));
        UserEntity user = new UserEntity();
        user.setFullName(request.fullName().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(Role.USER);
        user.setHotel(hotel);
        return toResponse(userRepository.save(user));
    }

    public List<AdminUserResponse> getUsers() {
        currentUser.requireAdmin("Потрібна авторизація", "Доступ лише для адміністратора");
        return userRepository.findAll().stream().map(this::toResponse).toList();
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
        UserEntity actor = currentUser.requireAdmin("Потрібна авторизація", "Доступ лише для адміністратора");
        if (!enabled && actor.getId().equals(userId)) {
            throw new ConflictException("Адміністратор не може вимкнути власний обліковий запис");
        }

        List<UserEntity> enabledAdmins = userRepository.findEnabledUsersByRoleForUpdate(Role.ADMIN);
        UserEntity target = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new NotFoundException("Користувача не знайдено"));
        if (!enabled && target.getRole() == Role.ADMIN && target.isEnabled() && enabledAdmins.size() <= 1) {
            throw new ConflictException("Не можна вимкнути останнього активного адміністратора");
        }

        target.setEnabled(enabled);
        userRepository.save(target);
        if (!enabled) refreshTokenRepository.revokeAllActiveByUserId(userId);
    }

    public void resetPassword(Long userId, String newPassword) {
        currentUser.requireAdmin("Потрібна авторизація", "Доступ лише для адміністратора");
        userCredentialService.resetPassword(userId, newPassword);
    }

    private AdminUserResponse toResponse(UserEntity user) {
        return new AdminUserResponse(user.getId(), user.getFullName(), user.getEmail(), user.getRole(),
                user.getHotel() == null ? null : user.getHotel().getId());
    }

}
