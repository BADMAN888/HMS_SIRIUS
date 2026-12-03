package com.sirius.sirius.service.reservation;

import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.service.billing.FolioService;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.FolioStatus;
import com.sirius.sirius.store.enums.ReservationCancellationReason;
import com.sirius.sirius.store.enums.ReservationStatus;
import com.sirius.sirius.store.enums.RoomStatus;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReservationLifecycleServiceTest {

    private ReservationRepository reservationRepository;
    private FolioRepository folioRepository;
    private AccrualRepository accrualRepository;
    private FolioService folioService;
    private ReservationIncludedBreakfastService includedBreakfastService;
    private ReservationHistoryService historyService;
    private ReservationChargeRecalculationService chargeRecalculationService;
    private Clock clock;
    private ReservationLifecycleService service;

    private ReservationEntity reservation;
    private RoomEntity room;
    private final LocalDateTime fixedNow = LocalDateTime.of(2026, 11, 28, 14, 0);

    @BeforeEach
    void setUp() {
        reservationRepository = mock(ReservationRepository.class);
        folioRepository = mock(FolioRepository.class);
        accrualRepository = mock(AccrualRepository.class);
        folioService = mock(FolioService.class);
        includedBreakfastService = mock(ReservationIncludedBreakfastService.class);
        historyService = mock(ReservationHistoryService.class);
        chargeRecalculationService = mock(ReservationChargeRecalculationService.class);
        clock = Clock.fixed(fixedNow.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

        com.sirius.sirius.security.HotelAccessService hotelAccess = mock(com.sirius.sirius.security.HotelAccessService.class);
        when(hotelAccess.canAccessReservation(any())).thenReturn(true);
        service = new ReservationLifecycleService(
                reservationRepository,
                folioRepository,
                accrualRepository,
                folioService,
                includedBreakfastService,
                historyService,
                chargeRecalculationService,
                clock,
                hotelAccess
        );

        room = new RoomEntity();
        room.setId(101L);
        room.setStatus(RoomStatus.AVAILABLE);

        reservation = new ReservationEntity();
        reservation.setId(1L);
        reservation.setStatus(ReservationStatus.RESERVED);
        reservation.setRoom(room);
        reservation.setCheckIn(fixedNow.minusHours(2));
        reservation.setCheckOut(fixedNow.plusDays(2));

        when(reservationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(reservation));
    }

    @Test
    void checkInSuccessfullySetsRoomOccupiedAndStatusInHouse() {
        service.checkIn(1L);

        assertEquals(ReservationStatus.IN_HOUSE, reservation.getStatus());
        assertEquals(RoomStatus.OCCUPIED, room.getStatus());
        assertEquals(fixedNow, reservation.getActualCheckIn());
        verify(historyService).record(reservation, "CHECKED_IN", "status", ReservationStatus.RESERVED, ReservationStatus.IN_HOUSE);
    }

    @Test
    void checkInFailsIfRoomIsNotAvailable() {
        room.setStatus(RoomStatus.DIRTY);

        ConflictException ex = assertThrows(ConflictException.class, () -> service.checkIn(1L));
        assertTrue(ex.getMessage().contains("Room cannot be checked in"));
        assertEquals(ReservationStatus.RESERVED, reservation.getStatus());
    }

    @Test
    void checkInFailsIfRoomIsOccupied() {
        room.setStatus(RoomStatus.OCCUPIED);

        ConflictException ex = assertThrows(ConflictException.class, () -> service.checkIn(1L));
        assertTrue(ex.getMessage().contains("Room cannot be checked in"));
        assertEquals(ReservationStatus.RESERVED, reservation.getStatus());
    }

    @Test
    void checkInFailsIfRoomStatusIsAvailableButRoomIsNotClean() {
        room.setClean(false);

        ConflictException ex = assertThrows(ConflictException.class, () -> service.checkIn(1L));
        assertTrue(ex.getMessage().contains("Room cannot be checked in"));
        assertEquals(ReservationStatus.RESERVED, reservation.getStatus());
    }

    @Test
    void checkInFailsIfCheckOutTimePassed() {
        reservation.setCheckOut(fixedNow.minusMinutes(1));

        ConflictException ex = assertThrows(ConflictException.class, () -> service.checkIn(1L));
        assertTrue(ex.getMessage().contains("check-out time has already arrived"));
    }

    @Test
    void checkOutSuccessfullyCompletesAndFreesRoomToCleaning() {
        reservation.setStatus(ReservationStatus.IN_HOUSE);
        room.setStatus(RoomStatus.OCCUPIED);
        when(folioRepository.findAllByReservationId(1L)).thenReturn(List.of());
        when(accrualRepository.findAllByReservationIdAndFolioIsNull(1L)).thenReturn(List.of());

        service.checkOut(1L);

        assertEquals(ReservationStatus.COMPLETED, reservation.getStatus());
        assertEquals(RoomStatus.CLEANING, room.getStatus());
        assertFalse(room.isClean());
        verify(includedBreakfastService).cancelRemaining(1L);
    }

    @Test
    void checkOutFailsWhenOutstandingFolioBalanceExists() {
        reservation.setStatus(ReservationStatus.IN_HOUSE);

        FolioEntity openFolio = new FolioEntity();
        openFolio.setStatus(FolioStatus.OPEN);
        openFolio.setTotalAmount(new BigDecimal("1500.00"));
        openFolio.setPaidAmount(new BigDecimal("1000.00")); // balance = 500.00

        when(folioRepository.findAllByReservationId(1L)).thenReturn(List.of(openFolio));
        when(accrualRepository.findAllByReservationIdAndFolioIsNull(1L)).thenReturn(List.of());

        ConflictException ex = assertThrows(ConflictException.class, () -> service.checkOut(1L));
        assertTrue(ex.getMessage().contains("outstanding balance"));
        assertEquals(ReservationStatus.IN_HOUSE, reservation.getStatus());
    }

    @Test
    void checkOutFailsWhenUnassignedActiveAccrualExists() {
        reservation.setStatus(ReservationStatus.IN_HOUSE);

        AccrualEntity unassignedAccrual = new AccrualEntity();
        unassignedAccrual.setAmount(new BigDecimal("200.00"));
        unassignedAccrual.setReversed(false);

        when(folioRepository.findAllByReservationId(1L)).thenReturn(List.of());
        when(accrualRepository.findAllByReservationIdAndFolioIsNull(1L)).thenReturn(List.of(unassignedAccrual));

        ConflictException ex = assertThrows(ConflictException.class, () -> service.checkOut(1L));
        assertTrue(ex.getMessage().contains("outstanding balance"));
    }

    @Test
    void noShowReversesReservationChargesAndRecordsHistory() {
        service.noShow(1L);

        assertEquals(ReservationStatus.NO_SHOW, reservation.getStatus());
        verify(chargeRecalculationService).reverseAllCharges(1L);
        verify(historyService).record(reservation, "NO_SHOW", "status", ReservationStatus.RESERVED, ReservationStatus.NO_SHOW);
        verify(includedBreakfastService).cancelRemaining(1L);
    }

    @Test
    void cancelReservationCancelsAndCancelsBreakfast() {
        service.cancel(1L, ReservationCancellationReason.GUEST_REQUEST);

        assertEquals(ReservationStatus.CANCELLED, reservation.getStatus());
        assertEquals(ReservationCancellationReason.GUEST_REQUEST, reservation.getCancellationReason());
        assertEquals(fixedNow, reservation.getCancelledAt());
        verify(includedBreakfastService).cancelRemaining(1L);
    }
}
