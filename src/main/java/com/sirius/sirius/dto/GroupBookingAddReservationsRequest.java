package com.sirius.sirius.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record GroupBookingAddReservationsRequest(
        @NotEmpty @Size(max = 50) List<@Valid GroupBookingRoomAddRequest> reservations
) {}
