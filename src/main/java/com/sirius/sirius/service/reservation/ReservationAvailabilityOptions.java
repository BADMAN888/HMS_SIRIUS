package com.sirius.sirius.service.reservation;

public record ReservationAvailabilityOptions(
        boolean allowInactiveRate,
        boolean allowUnlockedReservationReassignment
) {
    public static final ReservationAvailabilityOptions DEFAULT = new ReservationAvailabilityOptions(false, false);
    public static final ReservationAvailabilityOptions ALLOW_INACTIVE_RATE =
            new ReservationAvailabilityOptions(true, false);
    public static final ReservationAvailabilityOptions ALLOW_UNLOCKED_RESERVATION_REASSIGNMENT =
            new ReservationAvailabilityOptions(false, true);
    public static final ReservationAvailabilityOptions ALLOW_INACTIVE_RATE_AND_REASSIGNMENT =
            new ReservationAvailabilityOptions(true, true);

    public ReservationAvailabilityOptions includingInactiveRate() {
        return allowUnlockedReservationReassignment
                ? ALLOW_INACTIVE_RATE_AND_REASSIGNMENT
                : ALLOW_INACTIVE_RATE;
    }

    public ReservationAvailabilityOptions includingUnlockedReservationReassignment() {
        return allowInactiveRate
                ? ALLOW_INACTIVE_RATE_AND_REASSIGNMENT
                : ALLOW_UNLOCKED_RESERVATION_REASSIGNMENT;
    }
}
