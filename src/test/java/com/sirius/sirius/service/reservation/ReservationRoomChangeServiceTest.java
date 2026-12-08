package com.sirius.sirius.service.reservation;

import com.sirius.sirius.dto.ReservationResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.ReservationConflictException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.mappers.ReservationMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.RateEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.RoomCategoryEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.ReservationStatus;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.RoomRepository;
import com.sirius.sirius.store.repository.RoomUnavailabilityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationRoomChangeServiceTest {

    @Mock private ReservationRepository reservationRepository;
    @Mock private RoomRepository roomRepository;
    @Mock private RoomUnavailabilityRepository roomUnavailabilityRepository;
    @Mock private ReservationMapper reservationMapper;
    @Mock private ReservationAccrualService accrualService;
    @Mock private ReservationChargeRecalculationService recalculationService;
    @Mock private ReservationGuestService guestService;
    @Mock private ReservationValidationService validationService;
    @Mock private ReservationIncludedBreakfastService includedBreakfastService;
    @Mock private ReservationHistoryService historyService;
    @Mock private HotelAccessService hotelAccess;

    private ReservationAvailabilityService availabilityService;
    private ReservationService service;

    private HotelEntity hotel1;
    private HotelEntity hotel2;
    private RoomCategoryEntity standardCategory;
    private RoomCategoryEntity suiteCategory;
    private RoomEntity room101;
    private RoomEntity room102;
    private RoomEntity roomOtherHotel;
    private RateEntity standardRate;
    private ReservationEntity reservation;

    @BeforeEach
    void setUp() {
        availabilityService = new ReservationAvailabilityService(reservationRepository, roomUnavailabilityRepository);
        service = new ReservationService(
                reservationRepository,
                roomRepository,
                reservationMapper,
                availabilityService,
                accrualService,
                recalculationService,
                guestService,
                validationService,
                includedBreakfastService,
                historyService,
                hotelAccess,
                Clock.fixed(Instant.parse("2026-12-08T10:00:00Z"), ZoneOffset.UTC)
        );

        hotel1 = new HotelEntity();
        hotel1.setId(1L);
        hotel2 = new HotelEntity();
        hotel2.setId(2L);

        standardCategory = new RoomCategoryEntity();
        standardCategory.setId(10L);
        standardCategory.setHotel(hotel1);
        standardCategory.setCountOfBeds(2);

        suiteCategory = new RoomCategoryEntity();
        suiteCategory.setId(20L);
        suiteCategory.setHotel(hotel1);
        suiteCategory.setCountOfBeds(4);

        room101 = new RoomEntity();
        room101.setId(101L);
        room101.setHotel(hotel1);
        room101.setCategory(standardCategory);
        room101.setRoomNumber("101");

        room102 = new RoomEntity();
        room102.setId(102L);
        room102.setHotel(hotel1);
        room102.setCategory(standardCategory);
        room102.setRoomNumber("102");

        roomOtherHotel = new RoomEntity();
        roomOtherHotel.setId(201L);
        roomOtherHotel.setHotel(hotel2);
        roomOtherHotel.setCategory(standardCategory);
        roomOtherHotel.setRoomNumber("201");

        standardRate = new RateEntity();
        standardRate.setId(50L);
        standardRate.setCategory(standardCategory);
        standardRate.setActive(true);

        reservation = new ReservationEntity();
        reservation.setId(900L);
        reservation.setRoom(room101);
        reservation.setRate(standardRate);
        reservation.setStatus(ReservationStatus.RESERVED);
        reservation.setRoomLocked(false);
        reservation.setAdults(2);
        reservation.setChildren(0);
        reservation.setCheckIn(LocalDateTime.of(2026, 12, 10, 14, 0));
        reservation.setCheckOut(LocalDateTime.of(2026, 12, 12, 12, 0));
    }

    @Test
    void changeRoomSucceedsWithoutChangingDatesOrRecalculatingFinances() {
        LocalDateTime originalIn = reservation.getCheckIn();
        LocalDateTime originalOut = reservation.getCheckOut();
        ReservationResponse expected = mock(ReservationResponse.class);

        when(hotelAccess.canAccessReservation(900L)).thenReturn(true);
        when(hotelAccess.canAccessRoom(102L)).thenReturn(true);
        when(reservationRepository.findByIdForUpdate(900L)).thenReturn(Optional.of(reservation));
        when(roomRepository.findByIdForUpdate(102L)).thenReturn(Optional.of(room102));
        when(roomUnavailabilityRepository.existsByRoom_IdAndStartAtLessThanAndEndAtGreaterThan(any(), any(), any())).thenReturn(false);
        when(reservationRepository.existsOverlappingReservationExcludingId(eq(900L), eq(102L), any(), any(), any())).thenReturn(false);
        when(reservationMapper.toResponse(reservation)).thenReturn(expected);

        ReservationResponse result = service.changeRoom(900L, 102L);

        assertSame(expected, result);
        assertEquals(room102, reservation.getRoom());
        assertEquals(originalIn, reservation.getCheckIn());
        assertEquals(originalOut, reservation.getCheckOut());
        verify(historyService).record(reservation, "ROOM_CHANGED", "room", "101", "102");
        verifyNoInteractions(recalculationService, accrualService, includedBreakfastService);
    }

    @Test
    void changeRoomRejectsLockedReservation() {
        reservation.setRoomLocked(true);
        when(hotelAccess.canAccessReservation(900L)).thenReturn(true);
        when(hotelAccess.canAccessRoom(102L)).thenReturn(true);
        when(reservationRepository.findByIdForUpdate(900L)).thenReturn(Optional.of(reservation));

        assertThrows(ConflictException.class, () -> service.changeRoom(900L, 102L));
    }

    @Test
    void changeRoomRejectsDifferentHotel() {
        when(hotelAccess.canAccessReservation(900L)).thenReturn(true);
        when(hotelAccess.canAccessRoom(201L)).thenReturn(true);
        when(reservationRepository.findByIdForUpdate(900L)).thenReturn(Optional.of(reservation));
        when(roomRepository.findByIdForUpdate(201L)).thenReturn(Optional.of(roomOtherHotel));

        assertThrows(ForbiddenException.class, () -> service.changeRoom(900L, 201L));
    }

    @Test
    void changeRoomRejectsOverlappingReservationWithoutAutoReassigning() {
        when(hotelAccess.canAccessReservation(900L)).thenReturn(true);
        when(hotelAccess.canAccessRoom(102L)).thenReturn(true);
        when(reservationRepository.findByIdForUpdate(900L)).thenReturn(Optional.of(reservation));
        when(roomRepository.findByIdForUpdate(102L)).thenReturn(Optional.of(room102));
        when(roomUnavailabilityRepository.existsByRoom_IdAndStartAtLessThanAndEndAtGreaterThan(any(), any(), any())).thenReturn(false);
        when(reservationRepository.existsOverlappingReservationExcludingId(eq(900L), eq(102L), any(), any(), any())).thenReturn(true);

        assertThrows(ReservationConflictException.class, () -> service.changeRoom(900L, 102L));
        assertEquals(room101, reservation.getRoom());
    }

    @Test
    void changeRoomRejectsUnavailableRoom() {
        when(hotelAccess.canAccessReservation(900L)).thenReturn(true);
        when(hotelAccess.canAccessRoom(102L)).thenReturn(true);
        when(reservationRepository.findByIdForUpdate(900L)).thenReturn(Optional.of(reservation));
        when(roomRepository.findByIdForUpdate(102L)).thenReturn(Optional.of(room102));
        when(roomUnavailabilityRepository.existsByRoom_IdAndStartAtLessThanAndEndAtGreaterThan(any(), any(), any())).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.changeRoom(900L, 102L));
    }

    @Test
    void changeRoomRejectsIncompatibleCategoryForRate() {
        room102.setCategory(suiteCategory);
        when(hotelAccess.canAccessReservation(900L)).thenReturn(true);
        when(hotelAccess.canAccessRoom(102L)).thenReturn(true);
        when(reservationRepository.findByIdForUpdate(900L)).thenReturn(Optional.of(reservation));
        when(roomRepository.findByIdForUpdate(102L)).thenReturn(Optional.of(room102));

        assertThrows(ValidationException.class, () -> service.changeRoom(900L, 102L));
    }

    @Test
    void changeRoomEnforcesAccessPermissions() {
        when(hotelAccess.canAccessReservation(900L)).thenReturn(false);

        assertThrows(ForbiddenException.class, () -> service.changeRoom(900L, 102L));
    }
}
