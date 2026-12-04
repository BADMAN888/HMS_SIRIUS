package com.sirius.sirius.dto;

import com.sirius.sirius.store.enums.RoomStatus;
import com.sirius.sirius.store.enums.RoomView;

public record RoomResponse(

        Long id,

        String roomNumber,

        Integer floor,

        RoomStatus status,

        RoomView roomView,

        boolean clean,

        Long hotelId,

        Long categoryId,

        String building
) {
    public RoomResponse(
            Long id,
            String roomNumber,
            Integer floor,
            RoomStatus status,
            RoomView roomView,
            boolean clean,
            Long hotelId,
            Long categoryId
    ) {
        this(id, roomNumber, floor, status, roomView, clean, hotelId, categoryId, null);
    }
}
