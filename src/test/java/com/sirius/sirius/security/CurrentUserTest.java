package com.sirius.sirius.security;

import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.UnauthorizedException;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.enums.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CurrentUserTest {
    private final CurrentUser currentUser = new CurrentUser();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getRequiresAnAuthenticatedUserAndGetOrNullIsOptional() {
        assertNull(currentUser.getOrNull());
        UnauthorizedException error = assertThrows(UnauthorizedException.class, currentUser::get);
        assertEquals("Authenticated user not found", error.getMessage());
    }

    @Test
    void getReturnsTheAuthenticatedUser() {
        UserEntity user = user(Role.RECEPTIONIST);
        authenticate(user);

        assertSame(user, currentUser.get());
        assertSame(user, currentUser.getOrNull());
    }

    @Test
    void requireAdminReturnsAdminAndRejectsOtherRoles() {
        UserEntity admin = user(Role.ADMIN);
        authenticate(admin);
        assertSame(admin, currentUser.requireAdmin());

        authenticate(user(Role.RECEPTIONIST));
        ForbiddenException error = assertThrows(ForbiddenException.class, currentUser::requireAdmin);
        assertEquals("Access denied", error.getMessage());
    }

    private void authenticate(UserEntity user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, "", List.of()));
    }

    private UserEntity user(Role role) {
        UserEntity user = new UserEntity();
        user.setRole(role);
        return user;
    }
}
