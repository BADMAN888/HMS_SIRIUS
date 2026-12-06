package com.sirius.sirius.security;

import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.UnauthorizedException;
import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.enums.Permission;
import com.sirius.sirius.store.enums.Role;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class CurrentUser {
    public UserEntity get() {
        return get("Authenticated user not found");
    }

    public UserEntity get(String unauthorizedMessage) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof UserEntity user)) {
            throw new UnauthorizedException(unauthorizedMessage);
        }
        return user;
    }

    public UserEntity getOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof UserEntity user
                ? user
                : null;
    }

    public UserEntity requireAdmin() {
        return requireAdmin("Authenticated user not found", "Access denied");
    }

    public UserEntity requireAdmin(String unauthorizedMessage, String forbiddenMessage) {
        UserEntity user = get(unauthorizedMessage);
        if (user.getRole() != Role.ADMIN) {
            throw new ForbiddenException(forbiddenMessage);
        }
        return user;
    }

    public UserEntity requireUserManager(String unauthorizedMessage, String forbiddenMessage) {
        UserEntity user = get(unauthorizedMessage);
        boolean hasPermission = user.getPermissions() != null
                && user.getPermissions().contains(Permission.USERS_MANAGE);
        if (user.getRole() != Role.ADMIN && user.getRole() != Role.HOTEL_ADMIN && !hasPermission) {
            throw new ForbiddenException(forbiddenMessage);
        }
        return user;
    }
}
