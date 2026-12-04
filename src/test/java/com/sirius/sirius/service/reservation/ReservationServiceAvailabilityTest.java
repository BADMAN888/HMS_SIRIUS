package com.sirius.sirius.service.reservation;

import com.sirius.sirius.dto.ReservationRequest;
import com.sirius.sirius.dto.ReservationResponse;
import com.sirius.sirius.mappers.ReservationMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.RateEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.RoomCategoryEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.RoomStatus;
import com.sirius.sirius.store.enums.ReservationStatus;
import com.sirius.sirius.store.enums.TaxStatus;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.RoomRepository;
import com.sirius.sirius.store.repository.RoomUnavailabilityRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReservationServiceAvailabilityTest {

    @Test
    void futureReservationCanBeCreatedForRoomThatIsOccupiedToday() {
        ReservationRepository reservationRepository = mock(ReservationRepository.class);
        RoomRepository roomRepository = mock(RoomRepository.class);
        ReservationMapper reservationMapper = mock(ReservationMapper.class);
        RoomUnavailabilityRepository unavailabilityRepository = mock(RoomUnavailabilityRepository.class);
        ReservationAvailabilityService availabilityService = new ReservationAvailabilityService(
                reservationRepository, unavailabilityRepository);
        ReservationAccrualService accrualService = mock(ReservationAccrualService.class);
        ReservationChargeRecalculationService recalculationService = mock(ReservationChargeRecalculationService.class);
        ReservationGuestService guestService = mock(ReservationGuestService.class);
        ReservationValidationService validationService = mock(ReservationValidationService.class);
        ReservationIncludedBreakfastService breakfastService = mock(ReservationIncludedBreakfastService.class);
        ReservationHistoryService historyService = mock(ReservationHistoryService.class);
        HotelAccessService hotelAccess = mock(HotelAccessService.class);
        when(hotelAccess.canAccessReservation(6L)).thenReturn(true);
        when(hotelAccess.canAccessHotel(1L)).thenReturn(true);
        Clock clock = Clock.systemUTC();

        HotelEntity hotel = new HotelEntity();
        hotel.setId(1L);
        RoomCategoryEntity category = new RoomCategoryEntity();
        category.setId(2L);
        category.setHotel(hotel);
        category.setCountOfBeds(2);
        RoomEntity room = new RoomEntity();
        room.setId(3L);
        room.setHotel(hotel);
        room.setCategory(category);
        room.setStatus(RoomStatus.OCCUPIED);

        RateEntity rate = new RateEntity();
        rate.setId(4L);
        rate.setActive(true);
        rate.setCategory(category);
        ReservationEntity mappedReservation = new ReservationEntity();
        ReservationResponse expectedResponse = mock(ReservationResponse.class);
        LocalDateTime checkIn = LocalDateTime.now(clock).plusMonths(1);
        LocalDateTime checkOut = checkIn.plusDays(2);
        ReservationRequest request = new ReservationRequest(
                room.getId(), rate.getId(), category.getId(), null, false, Set.of(),
                checkIn, checkOut, 1, 0, null, null, null, null, null,
                "Future guest", null, null, false, false, false, false);

        when(roomRepository.findByIdForUpdate(room.getId())).thenReturn(Optional.of(room));
        when(validationService.findRate(rate.getId())).thenReturn(rate);
        when(validationService.findPaymentCategory(category.getId())).thenReturn(category);
        when(reservationRepository.findAllByRoomIdAndCheckInLessThanAndCheckOutGreaterThan(
                room.getId(), checkOut, checkIn)).thenReturn(List.of());
        when(reservationRepository.existsOverlappingReservation(room.getId(), checkIn, checkOut,
                List.of(ReservationStatus.CANCELLED, ReservationStatus.COMPLETED, ReservationStatus.NO_SHOW)))
                .thenReturn(false);
        when(unavailabilityRepository.existsByRoom_IdAndStartAtLessThanAndEndAtGreaterThan(
                room.getId(), checkOut, checkIn)).thenReturn(false);
        when(guestService.findGuests(Set.of())).thenReturn(Set.of());
        when(reservationMapper.toEntity(request)).thenReturn(mappedReservation);
        when(reservationRepository.saveAndFlush(mappedReservation)).thenReturn(mappedReservation);
        when(reservationMapper.toResponse(mappedReservation)).thenReturn(expectedResponse);

        ReservationService service = new ReservationService(
                reservationRepository,
                roomRepository,
                reservationMapper,
                availabilityService,
                accrualService,
                recalculationService,
                guestService,
                validationService,
                breakfastService,
                historyService,
                hotelAccess,
                clock);

        assertSame(expectedResponse, service.create(request));
    }

    @Test
    void reservationCanBeMovedToRoomThatIsDirtyTodayWhenRequestedDatesAreAvailable() {
        ReservationRepository reservationRepository = mock(ReservationRepository.class);
        RoomRepository roomRepository = mock(RoomRepository.class);
        ReservationMapper reservationMapper = mock(ReservationMapper.class);
        ReservationAvailabilityService availabilityService = mock(ReservationAvailabilityService.class);
        ReservationAccrualService accrualService = mock(ReservationAccrualService.class);
        ReservationChargeRecalculationService recalculationService = mock(ReservationChargeRecalculationService.class);
        ReservationGuestService guestService = mock(ReservationGuestService.class);
        ReservationValidationService validationService = mock(ReservationValidationService.class);
        ReservationIncludedBreakfastService breakfastService = mock(ReservationIncludedBreakfastService.class);
        ReservationHistoryService historyService = mock(ReservationHistoryService.class);
        HotelAccessService hotelAccess = mock(HotelAccessService.class);
        when(hotelAccess.canAccessReservation(6L)).thenReturn(true);
        when(hotelAccess.canAccessHotel(1L)).thenReturn(true);
        Clock clock = Clock.systemUTC();

        HotelEntity hotel = new HotelEntity();
        hotel.setId(1L);
        RoomCategoryEntity category = new RoomCategoryEntity();
        category.setId(2L);
        category.setHotel(hotel);
        RoomEntity currentRoom = new RoomEntity();
        currentRoom.setId(3L);
        currentRoom.setHotel(hotel);
        currentRoom.setCategory(category);
        currentRoom.setStatus(RoomStatus.AVAILABLE);
        RoomEntity requestedRoom = new RoomEntity();
        requestedRoom.setId(4L);
        requestedRoom.setHotel(hotel);
        requestedRoom.setCategory(category);
        requestedRoom.setStatus(RoomStatus.DIRTY);

        RateEntity rate = new RateEntity();
        rate.setId(5L);
        rate.setCategory(category);
        ReservationEntity existingReservation = new ReservationEntity();
        existingReservation.setId(6L);
        existingReservation.setStatus(ReservationStatus.RESERVED);
        existingReservation.setRoom(currentRoom);
        existingReservation.setRate(rate);
        existingReservation.setPaymentCategory(category);
        existingReservation.setCheckIn(LocalDateTime.now(clock).plusMonths(1));
        existingReservation.setCheckOut(existingReservation.getCheckIn().plusDays(2));
        existingReservation.setAdults(1);
        existingReservation.setChildren(0);
        existingReservation.setTaxStatus(TaxStatus.RESIDENT);
        existingReservation.setGuestName("Existing guest");
        ReservationRequest request = new ReservationRequest(
                requestedRoom.getId(), rate.getId(), category.getId(), null, false, Set.of(),
                existingReservation.getCheckIn(), existingReservation.getCheckOut(), 1, 0,
                TaxStatus.RESIDENT, null, null, null, null, "Existing guest", null, null,
                false, false, false, false);
        ReservationResponse expectedResponse = mock(ReservationResponse.class);

        when(reservationRepository.findByIdForUpdate(existingReservation.getId())).thenReturn(Optional.of(existingReservation));
        when(roomRepository.findByIdForUpdate(currentRoom.getId())).thenReturn(Optional.of(currentRoom));
        when(roomRepository.findByIdForUpdate(requestedRoom.getId())).thenReturn(Optional.of(requestedRoom));
        when(validationService.findRate(rate.getId())).thenReturn(rate);
        when(validationService.findPaymentCategory(category.getId())).thenReturn(category);
        when(reservationRepository.findAllByRoomIdAndCheckInLessThanAndCheckOutGreaterThan(
                requestedRoom.getId(), request.checkOut(), request.checkIn())).thenReturn(List.of());
        when(guestService.findGuests(Set.of())).thenReturn(Set.of());
        when(reservationRepository.saveAndFlush(existingReservation)).thenReturn(existingReservation);
        when(reservationMapper.toResponse(existingReservation)).thenReturn(expectedResponse);

        ReservationService service = new ReservationService(
                reservationRepository,
                roomRepository,
                reservationMapper,
                availabilityService,
                accrualService,
                recalculationService,
                guestService,
                validationService,
                breakfastService,
                historyService,
                hotelAccess,
                clock);

        assertSame(expectedResponse, service.update(existingReservation.getId(), request));
        assertEquals(requestedRoom, existingReservation.getRoom());
    }
}
