package com.sirius.sirius.store.enums;

import java.util.EnumSet;
import java.util.Set;

public enum Permission {
    RESERVATIONS_VIEW,
    RESERVATIONS_MANAGE,
    GUESTS_VIEW,
    GUESTS_MANAGE,
    FINANCE_VIEW,
    FINANCE_MANAGE,
    HOUSEKEEPING_ACCESS,
    REPORTS_VIEW,
    PRICING_MANAGE,
    HOTEL_SETTINGS_MANAGE,
    USERS_MANAGE,
    AUDIT_VIEW;

    public static Set<Permission> defaultForRole(Role role) {
        if (role == null) {
            return EnumSet.noneOf(Permission.class);
        }
        return switch (role) {
            case ADMIN, HOTEL_ADMIN -> EnumSet.allOf(Permission.class);
            case MANAGER -> EnumSet.of(
                    RESERVATIONS_VIEW,
                    RESERVATIONS_MANAGE,
                    GUESTS_VIEW,
                    GUESTS_MANAGE,
                    FINANCE_VIEW,
                    FINANCE_MANAGE,
                    HOUSEKEEPING_ACCESS,
                    REPORTS_VIEW,
                    PRICING_MANAGE,
                    HOTEL_SETTINGS_MANAGE,
                    AUDIT_VIEW
            );
            case ACCOUNTANT -> EnumSet.of(
                    RESERVATIONS_VIEW,
                    GUESTS_VIEW,
                    FINANCE_VIEW,
                    FINANCE_MANAGE,
                    REPORTS_VIEW
            );
            case RECEPTIONIST -> EnumSet.of(
                    RESERVATIONS_VIEW,
                    RESERVATIONS_MANAGE,
                    GUESTS_VIEW,
                    GUESTS_MANAGE,
                    FINANCE_VIEW,
                    FINANCE_MANAGE,
                    HOUSEKEEPING_ACCESS
            );
            case HOUSEKEEPING -> EnumSet.of(
                    HOUSEKEEPING_ACCESS
            );
            case VIEWER -> EnumSet.of(
                    RESERVATIONS_VIEW,
                    GUESTS_VIEW,
                    FINANCE_VIEW,
                    REPORTS_VIEW
            );
        };
    }
}
