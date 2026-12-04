package com.sirius.sirius.service.reservation;

import com.sirius.sirius.dto.RoomResponse;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.mappers.FolioMapper;
import com.sirius.sirius.mappers.RoomMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.enums.ReservationStatus;
import com.sirius.sirius.store.enums.RoomStatus;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.store.repository.CompanyRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.FolioStatusHistoryRepository;
import com.sirius.sirius.store.repository.GroupBookingRepository;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.PaymentRepository;
import com.sirius.sirius.store.repository.ProfileRepository;
import com.sirius.sirius.store.repository.RateRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.RoomRepository;
import com.sirius.sirius.store.repository.RoomUnavailabilityRepository;
import com.sirius.sirius.store.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GroupBookingRoomAvailabilityTest {

    @Test
    void availableRoomsIncludeRoomsOccupiedTodayWhenDatesAreFree() {
        HotelAccessService hotelAccess = mock(HotelAccessService.class);
        RoomRepository roomRepository = mock(RoomRepository.class);
        RoomUnavailabilityRepository unavailabilityRepository = mock(RoomUnavailabilityRepository.class);
        ReservationRepository reservationRepository = mock(ReservationRepository.class);
        RoomMapper roomMapper = mock(RoomMapper.class);
        GroupBookingService service = service(hotelAccess, roomRepository, unavailabilityRepository,
                reservationRepository, roomMapper);

        LocalDateTime checkIn = LocalDateTime.now().plusMonths(1);
        LocalDateTime checkOut = checkIn.plusDays(2);
        RoomEntity occupiedRoom = new RoomEntity();
        occupiedRoom.setId(30L);
        occupiedRoom.setStatus(RoomStatus.OCCUPIED);
        RoomResponse expectedRoom = mock(RoomResponse.class);
        when(hotelAccess.isAdmin()).thenReturn(true);
        when(hotelAccess.canAccessHotel(10L)).thenReturn(true);
        when(hotelAccess.canAccessCategory(20L)).thenReturn(true);
        when(roomRepository.findAllByHotelIdAndCategoryId(10L, 20L)).thenReturn(List.of(occupiedRoom));
        when(unavailabilityRepository.existsByRoom_IdAndStartAtLessThanAndEndAtGreaterThan(
                occupiedRoom.getId(), checkOut, checkIn)).thenReturn(false);
        when(reservationRepository.existsOverlappingReservation(occupiedRoom.getId(), checkIn, checkOut,
                List.of(ReservationStatus.CANCELLED, ReservationStatus.COMPLETED, ReservationStatus.NO_SHOW)))
                .thenReturn(false);
        when(roomMapper.toResponse(occupiedRoom)).thenReturn(expectedRoom);

        assertEquals(List.of(expectedRoom), service.getAvailableRooms(10L, 20L, checkIn, checkOut));
    }

    @Test
    void availableRoomsRejectCategoryFromAnotherHotel() {
        HotelAccessService hotelAccess = mock(HotelAccessService.class);
        GroupBookingService service = service(hotelAccess, mock(RoomRepository.class),
                mock(RoomUnavailabilityRepository.class), mock(ReservationRepository.class), mock(RoomMapper.class));

        LocalDateTime checkIn = LocalDateTime.now().plusMonths(1);
        LocalDateTime checkOut = checkIn.plusDays(2);
        when(hotelAccess.isAdmin()).thenReturn(false);
        when(hotelAccess.currentHotelId()).thenReturn(10L);
        when(hotelAccess.canAccessHotel(10L)).thenReturn(true);
        when(hotelAccess.canAccessCategory(21L)).thenReturn(false);

        assertThrows(ForbiddenException.class,
                () -> service.getAvailableRooms(10L, 21L, checkIn, checkOut));
    }

    @Test
    void availableRoomsRejectHotelWithoutAccess() {
        HotelAccessService hotelAccess = mock(HotelAccessService.class);
        GroupBookingService service = service(hotelAccess, mock(RoomRepository.class),
                mock(RoomUnavailabilityRepository.class), mock(ReservationRepository.class), mock(RoomMapper.class));

        LocalDateTime checkIn = LocalDateTime.now().plusMonths(1);
        LocalDateTime checkOut = checkIn.plusDays(2);
        when(hotelAccess.isAdmin()).thenReturn(false);
        when(hotelAccess.currentHotelId()).thenReturn(10L);

        assertThrows(ForbiddenException.class,
                () -> service.getAvailableRooms(11L, 20L, checkIn, checkOut));
    }

    private GroupBookingService service(
            HotelAccessService hotelAccess,
            RoomRepository roomRepository,
            RoomUnavailabilityRepository unavailabilityRepository,
            ReservationRepository reservationRepository,
            RoomMapper roomMapper
    ) {
        return new GroupBookingService(
                mock(GroupBookingRepository.class), mock(HotelRepository.class), reservationRepository,
                mock(ProfileRepository.class), mock(FolioRepository.class),
                mock(ReservationService.class), mock(ReservationLifecycleService.class),
                mock(ReservationCommentService.class), hotelAccess, mock(UserRepository.class),
                mock(CompanyRepository.class), mock(RateRepository.class), roomRepository, unavailabilityRepository,
                roomMapper, mock(FolioMapper.class), mock(AccrualRepository.class),
                mock(PaymentRepository.class), mock(FolioStatusHistoryRepository.class));
    }
}
