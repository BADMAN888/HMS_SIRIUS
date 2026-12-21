package com.sirius.sirius.service.reservation;

import com.sirius.sirius.store.enums.ComponentQuantityBasis;
import java.math.BigDecimal;

/** Quantities are per service date. Non-nightly rules apply on the first night only. */
public final class ComponentQuantityCalculator {
    private ComponentQuantityCalculator() {}

    public static boolean isNightly(ComponentQuantityBasis basis) {
        return switch (basis) {
            case ROOM_NIGHTS, GUEST_NIGHTS, ADULT_NIGHTS, CHILD_NIGHTS, PER_NIGHT, PER_GUEST_PER_NIGHT, PARENT_MULTIPLIER -> true;
            default -> false;
        };
    }

    public static BigDecimal quantity(ComponentQuantityBasis basis, BigDecimal multiplier,
                                      int adults, int children, BigDecimal parentQuantity) {
        return switch (basis) {
            case FIXED, PER_STAY, ROOM_NIGHTS, PER_NIGHT -> multiplier;
            case GUESTS, GUEST_NIGHTS, PER_GUEST, PER_GUEST_PER_NIGHT -> multiplier.multiply(BigDecimal.valueOf((long) adults + children));
            case ADULTS, ADULT_NIGHTS -> multiplier.multiply(BigDecimal.valueOf(adults));
            case CHILDREN, CHILD_NIGHTS -> multiplier.multiply(BigDecimal.valueOf(children));
            case PARENT_MULTIPLIER -> multiplier.multiply(parentQuantity);
        };
    }
}
