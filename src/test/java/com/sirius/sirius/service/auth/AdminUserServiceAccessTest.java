package com.sirius.sirius.service.auth;

import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.enums.Role;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.RefreshTokenRepository;
import com.sirius.sirius.store.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminUserServiceAccessTest {
    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void disablingUserRevokesTheirRefreshTokens() {
        UserRepository users = mock(UserRepository.class);
        RefreshTokenRepository tokens = mock(RefreshTokenRepository.class);
        UserEntity admin = user(1L, Role.ADMIN);
        UserEntity target = user(2L, Role.RECEPTIONIST);
        authenticate(admin);
        when(users.findEnabledUsersByRoleForUpdate(Role.ADMIN)).thenReturn(List.of(admin));
        when(users.findByIdForUpdate(2L)).thenReturn(Optional.of(target));
        when(users.save(any(UserEntity.class))).thenAnswer(call -> call.getArgument(0));
        AdminUserService service = service(users, tokens);

        service.setEnabled(2L, false);

        assertFalse(target.isEnabled());
        verify(tokens).revokeAllActiveByUserId(2L);
    }

    @Test
    void administratorCannotDisableSelfOrLastEnabledAdmin() {
        UserRepository users = mock(UserRepository.class);
        UserEntity admin = user(1L, Role.ADMIN);
        authenticate(admin);
        AdminUserService service = service(users, mock(RefreshTokenRepository.class));

        assertThrows(ConflictException.class, () -> service.setEnabled(1L, false));
        verify(users, never()).findEnabledUsersByRoleForUpdate(any());

        UserEntity otherAdmin = user(2L, Role.ADMIN);
        when(users.findEnabledUsersByRoleForUpdate(Role.ADMIN)).thenReturn(List.of(otherAdmin));
        when(users.findByIdForUpdate(2L)).thenReturn(Optional.of(otherAdmin));
        assertThrows(ConflictException.class, () -> service.setEnabled(2L, false));
    }

    @Test
    void adminPasswordResetUsesCredentialService() {
        UserRepository users = mock(UserRepository.class);
        UserCredentialService credentials = mock(UserCredentialService.class);
        UserEntity target = user(3L, Role.RECEPTIONIST);
        authenticate(user(1L, Role.ADMIN));
        when(users.findByIdForUpdate(3L)).thenReturn(Optional.of(target));
        AdminUserService service = new AdminUserService(users, mock(HotelRepository.class),
                mock(PasswordEncoder.class), credentials, mock(RefreshTokenRepository.class),
                new com.sirius.sirius.security.CurrentUser(), new com.sirius.sirius.security.HotelAccessService(
                mock(com.sirius.sirius.store.repository.ReservationRepository.class),
                mock(com.sirius.sirius.store.repository.RoomRepository.class),
                mock(com.sirius.sirius.store.repository.RoomCategoryRepository.class),
                mock(com.sirius.sirius.store.repository.RateRepository.class),
                mock(com.sirius.sirius.store.repository.FacilityRepository.class),
                mock(com.sirius.sirius.store.repository.FolioRepository.class),
                mock(com.sirius.sirius.store.repository.AccrualRepository.class),
                mock(com.sirius.sirius.store.repository.PaymentRepository.class),
                mock(com.sirius.sirius.store.repository.BalanceAccountRepository.class),
                mock(com.sirius.sirius.store.repository.CashRegisterRepository.class),
                mock(com.sirius.sirius.store.repository.ProfileRepository.class),
                mock(com.sirius.sirius.store.repository.GuestDocumentRepository.class),
                mock(com.sirius.sirius.store.repository.GroupBookingRepository.class),
                mock(com.sirius.sirius.store.repository.RoomUnavailabilityRepository.class),
                new com.sirius.sirius.security.CurrentUser()));

        service.resetPassword(3L, "new-password-long");

        verify(credentials).resetPassword(3L, "new-password-long");
    }

    private AdminUserService service(UserRepository users, RefreshTokenRepository tokens) {
        return new AdminUserService(users, mock(HotelRepository.class), mock(PasswordEncoder.class),
                mock(UserCredentialService.class), tokens,
                new com.sirius.sirius.security.CurrentUser(), new com.sirius.sirius.security.HotelAccessService(
                mock(com.sirius.sirius.store.repository.ReservationRepository.class),
                mock(com.sirius.sirius.store.repository.RoomRepository.class),
                mock(com.sirius.sirius.store.repository.RoomCategoryRepository.class),
                mock(com.sirius.sirius.store.repository.RateRepository.class),
                mock(com.sirius.sirius.store.repository.FacilityRepository.class),
                mock(com.sirius.sirius.store.repository.FolioRepository.class),
                mock(com.sirius.sirius.store.repository.AccrualRepository.class),
                mock(com.sirius.sirius.store.repository.PaymentRepository.class),
                mock(com.sirius.sirius.store.repository.BalanceAccountRepository.class),
                mock(com.sirius.sirius.store.repository.CashRegisterRepository.class),
                mock(com.sirius.sirius.store.repository.ProfileRepository.class),
                mock(com.sirius.sirius.store.repository.GuestDocumentRepository.class),
                mock(com.sirius.sirius.store.repository.GroupBookingRepository.class),
                mock(com.sirius.sirius.store.repository.RoomUnavailabilityRepository.class),
                new com.sirius.sirius.security.CurrentUser()));
    }

    private void authenticate(UserEntity user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", List.of()));
    }

    private UserEntity user(long id, Role role) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setRole(role);
        user.setEnabled(true);
        return user;
    }
}
