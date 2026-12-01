package com.sirius.sirius.service.reservation;

import com.sirius.sirius.dto.RoomResponse;
import com.sirius.sirius.mappers.FolioMapper;
import com.sirius.sirius.mappers.RoomMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.enums.ReservationStatus;
import com.sirius.sirius.store.enums.RoomStatus;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.store.repository.CompanyRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.GroupBookingRepository;
import com.sirius.sirius.store.repository.HotelRepository;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GroupBookingRoomAvailabilityTest {

    @Test
    void availableRoomsIncludeRoomsOccupiedTodayWhenDatesAreFree() {
        GroupBookingRepository groupRepository = mock(GroupBookingRepository.class);
        HotelRepository hotelRepository = mock(HotelRepository.class);
        ReservationRepository reservationRepository = mock(ReservationRepository.class);
        ProfileRepository profileRepository = mock(ProfileRepository.class);
        FolioRepository folioRepository = mock(FolioRepository.class);
        ReservationService reservationService = mock(ReservationService.class);
        ReservationLifecycleService lifecycleService = mock(ReservationLifecycleService.class);
        ReservationCommentService commentService = mock(ReservationCommentService.class);
        HotelAccessService hotelAccess = mock(HotelAccessService.class);
        UserRepository userRepository = mock(UserRepository.class);
        CompanyRepository companyRepository = mock(CompanyRepository.class);
        RateRepository rateRepository = mock(RateRepository.class);
        RoomRepository roomRepository = mock(RoomRepository.class);
        RoomUnavailabilityRepository unavailabilityRepository = mock(RoomUnavailabilityRepository.class);
        RoomMapper roomMapper = mock(RoomMapper.class);
        FolioMapper folioMapper = mock(FolioMapper.class);
        AccrualRepository accrualRepository = mock(AccrualRepository.class);

        GroupBookingService service = new GroupBookingService(
                groupRepository, hotelRepository, reservationRepository, profileRepository, folioRepository,
                reservationService, lifecycleService, commentService, hotelAccess, userRepository,
                companyRepository, rateRepository, roomRepository, unavailabilityRepository, roomMapper,
                folioMapper, accrualRepository, mock(com.sirius.sirius.store.repository.PaymentRepository.class), mock(com.sirius.sirius.store.repository.FolioStatusHistoryRepository.class));

        LocalDateTime checkIn = LocalDateTime.now().plusMonths(1);
        LocalDateTime checkOut = checkIn.plusDays(2);
        RoomEntity occupiedRoom = new RoomEntity();
        occupiedRoom.setId(30L);
        occupiedRoom.setStatus(RoomStatus.OCCUPIED);
        RoomResponse expectedRoom = mock(RoomResponse.class);
        when(hotelAccess.isAdmin()).thenReturn(true);
        when(roomRepository.findAllByHotelIdAndCategoryId(10L, 20L)).thenReturn(List.of(occupiedRoom));
        when(unavailabilityRepository.existsByRoom_IdAndStartAtLessThanAndEndAtGreaterThan(
                occupiedRoom.getId(), checkOut, checkIn)).thenReturn(false);
        when(reservationRepository.existsOverlappingReservation(occupiedRoom.getId(), checkIn, checkOut,
                List.of(ReservationStatus.CANCELLED, ReservationStatus.COMPLETED, ReservationStatus.NO_SHOW)))
                .thenReturn(false);
        when(roomMapper.toResponse(occupiedRoom)).thenReturn(expectedRoom);

        assertEquals(List.of(expectedRoom), service.getAvailableRooms(10L, 20L, checkIn, checkOut));
    }
}
