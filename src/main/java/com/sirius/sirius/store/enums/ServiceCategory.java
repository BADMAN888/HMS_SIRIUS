package com.sirius.sirius.store.enums;

public enum ServiceCategory {
    ACCOMMODATION, FOOD_BEVERAGE, SPA_WELLNESS, SPORTS_FITNESS, TRANSPORTATION,
    HOUSEKEEPING_LAUNDRY, BUSINESS_SERVICES, ENTERTAINMENT, CONCIERGE_SERVICES,
    GUEST_SERVICES, KIDS_SERVICES, PET_SERVICES, EVENTS_WEDDINGS, RETAIL_SERVICES,
    FINANCIAL_SERVICES, MEDICAL_SERVICES, SECURITY_SERVICES, VIP_SERVICES, ECO_SPECIAL_SERVICES;

    public static ServiceCategory fromLegacyType(FacilityType type) {
        if (type == null) return null;
        return switch (type) {
            case TAX, TOURIST_TAX -> null;
            case ACCOMMODATION, EARLY_CHECK_IN, LATE_CHECK_OUT -> ACCOMMODATION;
            case FOOD_BEVERAGE, BREAKFAST, MINIBAR, ROOM_SERVICE -> FOOD_BEVERAGE;
            case SPA -> SPA_WELLNESS;
            case PARKING, TRANSFER -> TRANSPORTATION;
            case LAUNDRY -> HOUSEKEEPING_LAUNDRY;
            case ENTERTAINMENT -> ENTERTAINMENT;
            case PETS -> PET_SERVICES;
            case RENTAL, STANDARD -> GUEST_SERVICES;
        };
    }
}
