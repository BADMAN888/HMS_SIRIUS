package com.sirius.sirius.service.auth;

import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.repository.RefreshTokenRepository;
import com.sirius.sirius.store.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class UserCredentialService {
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    @Transactional
    public void resetPassword(Long userId, String newPassword) {
        UserEntity user = findForUpdate(userId);
        updatePassword(user, newPassword);
    }

    @Transactional
    public void changeOwnPassword(Long userId, String currentPassword, String newPassword) {
        UserEntity user = findForUpdate(userId);
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new ValidationException("Current password is incorrect");
        }
        updatePassword(user, newPassword);
    }

    private UserEntity findForUpdate(Long userId) {
        return users.findByIdForUpdate(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    private void updatePassword(UserEntity user, String newPassword) {
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setPasswordChangedAt(clock.instant().truncatedTo(ChronoUnit.SECONDS));
        users.save(user);
        refreshTokens.revokeAllActiveByUserId(user.getId());
    }
}
