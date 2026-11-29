package com.sirius.sirius.service.reservation;

import com.sirius.sirius.exception.ReservationConflictException;
import com.sirius.sirius.store.entity.billing.RateEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.RoomCategoryEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.enums.RoomStatus;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.RoomUnavailabilityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReservationAvailabilityServiceTest {

    private ReservationRepository reservationRepository;
    private RoomUnavailabilityRepository unavailabilityRepository;
    private ReservationAvailabilityService service;
    private RoomEntity room;
    private RateEntity rate;
    private LocalDateTime checkIn;
    private LocalDateTime checkOut;

    @BeforeEach
    void setUp() {
        reservationRepository = mock(ReservationRepository.class);
        unavailabilityRepository = mock(RoomUnavailabilityRepository.class);
        service = new ReservationAvailabilityService(reservationRepository, unavailabilityRepository);

        HotelEntity hotel = new HotelEntity();
        hotel.setId(1L);
        RoomCategoryEntity category = new RoomCategoryEntity();
        category.setId(2L);
        category.setHotel(hotel);
        category.setCountOfBeds(2);
        room = new RoomEntity();
        room.setId(3L);
        room.setHotel(hotel);
        room.setCategory(category);
        room.setStatus(RoomStatus.OCCUPIED);

        rate = new RateEntity();
        rate.setId(4L);
        rate.setActive(true);
        rate.setCategory(category);

        checkIn = LocalDateTime.now().plusMonths(1);
        checkOut = checkIn.plusDays(2);
        when(unavailabilityRepository.existsByRoom_IdAndStartAtLessThanAndEndAtGreaterThan(
                room.getId(), checkOut, checkIn)).thenReturn(false);
    }

    @Test
    void rejectsOverlappingActiveReservationDatesRegardlessOfPhysicalRoomStatus() {
        when(reservationRepository.existsOverlappingReservation(
                room.getId(), checkIn, checkOut, List.of(
                        com.sirius.sirius.store.enums.ReservationStatus.CANCELLED,
                        com.sirius.sirius.store.enums.ReservationStatus.COMPLETED,
                        com.sirius.sirius.store.enums.ReservationStatus.NO_SHOW
                ))).thenReturn(true);

        assertThrows(ReservationConflictException.class,
                () -> service.validate(room, rate, 1, 0, checkIn, checkOut));
    }
}
