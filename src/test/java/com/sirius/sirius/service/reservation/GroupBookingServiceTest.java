package com.sirius.sirius.service.reservation;

import com.sirius.sirius.dto.ReservationResponse;
import com.sirius.sirius.mappers.FolioMapper;
import com.sirius.sirius.mappers.RoomMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.reservation.GroupBookingEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.ReservationStatus;
import com.sirius.sirius.store.repository.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GroupBookingServiceTest {

    @Test
    void closeMarksReservedReservationsNoShowAndChecksBalanceAfterwards() {
        ReservationEntity reserved = reservation(1L, ReservationStatus.RESERVED);
        Fixture fixture = fixture(reserved);
        when(fixture.reservationService.getById(1L)).thenAnswer(invocation -> response(reserved));
        doAnswer(invocation -> { reserved.setStatus(ReservationStatus.NO_SHOW); return null; })
                .when(fixture.lifecycle).noShow(1L);

        var response = fixture.service.close(4L);

        assertEquals("CANCELLED", response.group().status());
        verify(fixture.lifecycle).noShow(1L);
        verify(fixture.lifecycle, never()).checkOut(anyLong());
    }

    @Test
    void closeChecksOutInHouseReservations() {
        ReservationEntity inHouse = reservation(2L, ReservationStatus.IN_HOUSE);
        Fixture fixture = fixture(inHouse);
        when(fixture.reservationService.getById(2L)).thenAnswer(invocation -> response(inHouse));
        doAnswer(invocation -> { inHouse.setStatus(ReservationStatus.COMPLETED); return null; })
                .when(fixture.lifecycle).checkOut(2L);

        var response = fixture.service.close(4L);

        assertEquals(ReservationStatus.COMPLETED, inHouse.getStatus());
        verify(fixture.lifecycle).checkOut(2L);
        verify(fixture.lifecycle, never()).noShow(anyLong());
        assertEquals(BigDecimal.ZERO, response.group().balance());
    }

    @Test
    void noShowChargeReversalLeavesNoActiveCharges() {
        ReservationRepository reservations = mock(ReservationRepository.class);
        AccrualRepository accruals = mock(AccrualRepository.class);
        FolioRepository folios = mock(FolioRepository.class);
        ReservationAccrualService accrualService = mock(ReservationAccrualService.class);
        ReservationEntity reservation = reservation(3L, ReservationStatus.RESERVED);
        when(reservations.findByIdForUpdate(3L)).thenReturn(Optional.of(reservation));
        FolioEntity folio = new FolioEntity();
        folio.setId(30L);
        folio.setStatus(com.sirius.sirius.store.enums.FolioStatus.OPEN);
        folio.setPaidAmount(BigDecimal.ZERO);
        AccrualEntity charge = new AccrualEntity();
        charge.setAmount(new BigDecimal("125.00"));
        charge.setFolio(folio);
        folio.setAccruals(new ArrayList<>(List.of(charge)));
        when(accruals.findAllByReservationId(3L)).thenReturn(List.of(charge));
        when(folios.findByIdForUpdate(30L)).thenReturn(Optional.of(folio));
        when(accruals.findAllByFolioId(30L)).thenReturn(List.of(charge));
        ReservationChargeRecalculationService charges = new ReservationChargeRecalculationService(
                reservations, accruals, folios, accrualService,
                java.time.Clock.systemUTC());

        charges.reverseAllCharges(3L);

        assertTrue(charge.isReversed());
        assertEquals(BigDecimal.ZERO, folio.getTotalAmount());
        verify(accruals).saveAllAndFlush(List.of(charge));
    }

    private Fixture fixture(ReservationEntity reservation) {
        HotelAccessService access = mock(HotelAccessService.class);
        when(access.canAccessHotel(8L)).thenReturn(true);
        GroupBookingRepository groups = mock(GroupBookingRepository.class);
        GroupBookingEntity group = new GroupBookingEntity();
        group.setId(4L);
        group.setReference("GRP-4");
        group.setGroupName("Group");
        group.setHotel(new HotelEntity());
        group.getHotel().setId(8L);
        group.getHotel().setHotelName("Hotel");
        group.setCheckIn(LocalDateTime.of(2026, 1, 1, 14, 0));
        group.setCheckOut(LocalDateTime.of(2026, 1, 2, 11, 0));
        group.setReservations(new ArrayList<>(List.of(reservation)));
        when(groups.findWithReservationsById(4L)).thenReturn(Optional.of(group));
        FolioRepository folios = mock(FolioRepository.class);
        when(folios.findAllByReservationId(reservation.getId())).thenReturn(List.of());
        when(folios.findAllByGroupBookingId(4L)).thenReturn(List.of());
        ReservationService reservationService = mock(ReservationService.class);
        ReservationLifecycleService lifecycle = mock(ReservationLifecycleService.class);
        GroupBookingService service = new GroupBookingService(groups, mock(HotelRepository.class),
                mock(ReservationRepository.class), mock(ProfileRepository.class), folios, reservationService,
                lifecycle, mock(ReservationCommentService.class), access, mock(UserRepository.class),
                mock(CompanyRepository.class), mock(RateRepository.class), mock(RoomRepository.class),
                mock(RoomUnavailabilityRepository.class), mock(RoomMapper.class), mock(FolioMapper.class),
                mock(AccrualRepository.class), mock(com.sirius.sirius.store.repository.PaymentRepository.class), mock(com.sirius.sirius.store.repository.FolioStatusHistoryRepository.class));
        return new Fixture(service, lifecycle, reservationService);
    }

    private ReservationEntity reservation(Long id, ReservationStatus status) {
        ReservationEntity reservation = new ReservationEntity();
        reservation.setId(id);
        reservation.setStatus(status);
        reservation.setAdults(1);
        reservation.setChildren(0);
        return reservation;
    }

    private ReservationResponse response(ReservationEntity reservation) {
        return new ReservationResponse(reservation.getId(), "R-" + reservation.getId(), null, null,
                null, null, null, null, null, null, false, java.util.Set.of(), null, null, null,
                reservation.getAdults(), reservation.getChildren(), null, reservation.getStatus(), null,
                List.of(), null, null, null, null, null, null, null);
    }

    private record Fixture(GroupBookingService service, ReservationLifecycleService lifecycle,
            ReservationService reservationService) {}
}
