package com.sirius.sirius.service.reservation;

import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.mappers.ReservationMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.RoomRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class ReservationServiceHotelFilterTest {
    @Test
    void hotelFilterQueriesOnlyTheRequestedHotel() {
        ReservationRepository reservations = mock(ReservationRepository.class);
        HotelAccessService access = mock(HotelAccessService.class);
        when(access.canAccessHotel(12L)).thenReturn(true);
        var service = service(reservations, access);
        var pageable = PageRequest.of(0, 100);
        when(reservations.findAllByRoom_Hotel_Id(12L, pageable)).thenReturn(Page.empty(pageable));

        service.getAll(pageable, 12L);

        verify(reservations).findAllByRoom_Hotel_Id(12L, pageable);
        verify(reservations, never()).findAll(any(org.springframework.data.domain.Pageable.class));
    }

    @Test
    void hotelFilterRejectsHotelsTheCurrentUserCannotAccess() {
        ReservationRepository reservations = mock(ReservationRepository.class);
        HotelAccessService access = mock(HotelAccessService.class);
        when(access.canAccessHotel(12L)).thenReturn(false);

        assertThrows(ForbiddenException.class, () -> service(reservations, access)
                .getAll(PageRequest.of(0, 100), 12L));
        verifyNoInteractions(reservations);
    }

    private ReservationService service(ReservationRepository reservations, HotelAccessService access) {
        return new ReservationService(
                reservations,
                mock(RoomRepository.class),
                mock(ReservationMapper.class),
                mock(ReservationAvailabilityService.class),
                mock(ReservationAccrualService.class),
                mock(ReservationChargeRecalculationService.class),
                mock(ReservationGuestService.class),
                mock(ReservationValidationService.class),
                mock(ReservationIncludedBreakfastService.class),
                mock(ReservationHistoryService.class),
                access,
                Clock.systemUTC());
    }
}
