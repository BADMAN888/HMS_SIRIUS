package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.AccrualResponse;
import com.sirius.sirius.dto.FacilityPriceResponse;
import com.sirius.sirius.dto.PackageAccrualRequest;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.mappers.AccrualMapper;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.FacilityEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.billing.ServiceComponentEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.hotel.RoomEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.ComponentPriceSource;
import com.sirius.sirius.store.enums.ComponentQuantityBasis;
import com.sirius.sirius.store.enums.FolioStatus;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.store.repository.CustomerRepository;
import com.sirius.sirius.store.repository.FacilityRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import com.sirius.sirius.store.repository.ServiceComponentRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FacilityPackageAccrualServiceTest {

    private static final LocalDate SERVICE_DATE = LocalDate.of(2026, 2, 2);

    private final FacilityRepository facilityRepository = mock(FacilityRepository.class);
    private final ServiceComponentRepository componentRepository =
            mock(ServiceComponentRepository.class);
    private final ReservationRepository reservationRepository = mock(ReservationRepository.class);
    private final FolioRepository folioRepository = mock(FolioRepository.class);
    private final CustomerRepository customerRepository = mock(CustomerRepository.class);
    private final AccrualRepository accrualRepository = mock(AccrualRepository.class);
    private final FacilityPriceService facilityPriceService = mock(FacilityPriceService.class);
    private final AccrualMapper accrualMapper = mock(AccrualMapper.class);
    private final AccrualIdempotencyService idempotencyService =
            mock(AccrualIdempotencyService.class);
    private final FacilityPackageAccrualService service =
            new FacilityPackageAccrualService(
                    facilityRepository,
                    componentRepository,
                    reservationRepository,
                    folioRepository,
                    customerRepository,
                    accrualRepository,
                    facilityPriceService,
                    accrualMapper,
                    Clock.systemUTC(),
                    idempotencyService,
                    new TaxCalculationService()
            );

    @Test
    void packageExpandsNestedComponentsAndRoundsQuantityBeforeAmount() {
        FacilityEntity packageFacility = facility(100L, "Spa Package");
        FacilityEntity parentFacility = facility(300L, "Package service");
        FacilityEntity leafFacility = facility(200L, "Massage");
        ServiceComponentEntity root = component(
                1L, parentFacility, packageFacility,
                ComponentPriceSource.NONE, ComponentQuantityBasis.PER_NIGHT,
                "1.000"
        );
        ServiceComponentEntity child = component(
                2L, leafFacility, parentFacility,
                ComponentPriceSource.FACILITY_PRICE, ComponentQuantityBasis.PARENT_MULTIPLIER,
                "0.333"
        );

        when(facilityRepository.findById(100L)).thenReturn(Optional.of(packageFacility));
        when(componentRepository.findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(100L))
                .thenReturn(List.of(root));
        when(componentRepository.findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(300L))
                .thenReturn(List.of(child));
        when(componentRepository.findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(200L))
                .thenReturn(List.of());
        when(idempotencyService.findExisting(eq(7L), eq("pkg-key"), anyString()))
                .thenReturn(null);
        when(facilityPriceService.getPriceForDate(200L, SERVICE_DATE))
                .thenReturn(price(200L, "100.00"));
        when(accrualRepository.saveAll(any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.create(request(100L, "1.5", "pkg-key", null, null));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<AccrualEntity>> saved = ArgumentCaptor.forClass(List.class);
        verify(accrualRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).hasSize(1);
        AccrualEntity row = saved.getValue().getFirst();
        assertThat(row.getQuantity()).isEqualByComparingTo("0.500");
        assertThat(row.getAmount()).isEqualByComparingTo("50.00");
        assertThat(row.getHotel().getId()).isEqualTo(7L);
        assertThat(row.getServiceDate()).isEqualTo(SERVICE_DATE);
    }

    @Test
    void packageRequestReplaysSameIdempotencyKeyWithoutCreatingRows() {
        FacilityEntity packageFacility = facility(100L, "Spa Package");
        AccrualEntity existing = AccrualEntity.builder().id(50L).build();
        when(facilityRepository.findById(100L)).thenReturn(Optional.of(packageFacility));
        when(idempotencyService.findExisting(eq(7L), eq("pkg-key"), anyString()))
                .thenReturn(List.of(existing));
        when(accrualMapper.toResponse(existing))
                .thenReturn(response(50L));

        List<AccrualResponse> result = service.create(
                request(100L, "1", "pkg-key", null, null)
        );

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().id()).isEqualTo(50L);
        verify(accrualRepository, never()).saveAll(any());
        verify(facilityPriceService, never()).getPriceForDate(any(), any());
    }

    @Test
    void packageCannotBeAddedToClosedFolio() {
        FacilityEntity packageFacility = facility(100L, "Spa Package");
        FacilityEntity leafFacility = facility(200L, "Massage");
        ServiceComponentEntity root = component(
                1L, leafFacility, packageFacility,
                ComponentPriceSource.FACILITY_PRICE, ComponentQuantityBasis.FIXED, "1.000"
        );
        FolioEntity folio = new FolioEntity();
        folio.setId(5L);
        folio.setHotel(hotel(7L));
        folio.setStatus(FolioStatus.CLOSED);

        when(facilityRepository.findById(100L)).thenReturn(Optional.of(packageFacility));
        when(componentRepository.findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(100L))
                .thenReturn(List.of(root));
        when(idempotencyService.findExisting(eq(7L), eq("pkg-key"), anyString()))
                .thenReturn(null);
        when(folioRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(folio));

        assertThatThrownBy(() -> service.create(
                request(100L, "1", "pkg-key", null, 5L)
        )).isInstanceOf(ConflictException.class)
                .hasMessageContaining("закритого Folio");

        verify(accrualRepository, never()).saveAll(any());
    }

    @Test
    void packageRejectsReservationFromAnotherHotel() {
        FacilityEntity packageFacility = facility(100L, "Spa Package");
        FacilityEntity leafFacility = facility(200L, "Massage");
        ServiceComponentEntity root = component(
                1L, leafFacility, packageFacility,
                ComponentPriceSource.FACILITY_PRICE, ComponentQuantityBasis.FIXED, "1.000"
        );
        ReservationEntity foreignReservation = reservation(41L, 8L);

        when(facilityRepository.findById(100L)).thenReturn(Optional.of(packageFacility));
        when(componentRepository.findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(100L))
                .thenReturn(List.of(root));
        when(idempotencyService.findExisting(eq(7L), eq("pkg-key"), anyString()))
                .thenReturn(null);
        when(reservationRepository.findById(41L))
                .thenReturn(Optional.of(foreignReservation));

        assertThatThrownBy(() -> service.create(
                request(100L, "1", "pkg-key", 41L, null)
        )).isInstanceOf(ValidationException.class)
                .hasMessageContaining("різних готелів");

        verify(accrualRepository, never()).saveAll(any());
    }

    @Test
    void packageRejectsServiceDateOutsideStay() {
        FacilityEntity packageFacility = facility(100L, "Spa Package");
        FacilityEntity leafFacility = facility(200L, "Massage");
        ServiceComponentEntity root = component(
                1L, leafFacility, packageFacility,
                ComponentPriceSource.FACILITY_PRICE, ComponentQuantityBasis.FIXED, "1.000"
        );
        ReservationEntity reservation = reservation(41L, 7L);
        reservation.setCheckIn(LocalDateTime.of(2026, 2, 1, 14, 0));
        reservation.setCheckOut(LocalDateTime.of(2026, 2, 5, 12, 0));

        when(facilityRepository.findById(100L)).thenReturn(Optional.of(packageFacility));
        when(componentRepository.findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(100L))
                .thenReturn(List.of(root));
        when(idempotencyService.findExisting(eq(7L), eq("pkg-key"), anyString()))
                .thenReturn(null);
        when(reservationRepository.findById(41L)).thenReturn(Optional.of(reservation));

        assertThatThrownBy(() -> service.create(new PackageAccrualRequest(
                100L, 41L, null, null, LocalDate.of(2026, 2, 5),
                BigDecimal.ONE, 1, "pkg-key"
        ))).isInstanceOf(ValidationException.class)
                .hasMessageContaining("періоду проживання");

        verify(accrualRepository, never()).saveAll(any());
    }

    private PackageAccrualRequest request(
            Long facilityId,
            String quantity,
            String key,
            Long reservationId,
            Long folioId
    ) {
        return new PackageAccrualRequest(
                facilityId, reservationId, null, folioId, SERVICE_DATE,
                new BigDecimal(quantity), 1, key
        );
    }

    private FacilityEntity facility(Long id, String name) {
        return FacilityEntity.builder()
                .id(id)
                .hotel(hotel(7L))
                .name(name)
                .unit("service")
                .active(true)
                .build();
    }

    private HotelEntity hotel(Long id) {
        HotelEntity hotel = new HotelEntity();
        hotel.setId(id);
        return hotel;
    }

    private ServiceComponentEntity component(
            Long id,
            FacilityEntity facility,
            FacilityEntity parentFacility,
            ComponentPriceSource priceSource,
            ComponentQuantityBasis quantityBasis,
            String multiplier
    ) {
        return ServiceComponentEntity.builder()
                .id(id)
                .facility(facility)
                .parentFacility(parentFacility)
                .priceSource(priceSource)
                .quantityBasis(quantityBasis)
                .multiplier(new BigDecimal(multiplier))
                .active(true)
                .included(true)
                .build();
    }

    private FacilityPriceResponse price(Long facilityId, String value) {
        return new FacilityPriceResponse(
                1L, facilityId, "Massage", new BigDecimal(value),
                LocalDate.of(2020, 1, 1), null
        );
    }

    private ReservationEntity reservation(Long id, Long hotelId) {
        RoomEntity room = new RoomEntity();
        room.setHotel(hotel(hotelId));
        ReservationEntity reservation = new ReservationEntity();
        reservation.setId(id);
        reservation.setRoom(room);
        reservation.setCheckIn(LocalDateTime.of(2026, 2, 1, 14, 0));
        reservation.setCheckOut(LocalDateTime.of(2026, 2, 5, 12, 0));
        return reservation;
    }

    private AccrualResponse response(Long id) {
        return new AccrualResponse(
                id, 7L, null, null, null, 200L, 2L, 1L,
                true, ComponentPriceSource.FACILITY_PRICE,
                ComponentQuantityBasis.PARENT_MULTIPLIER, new BigDecimal("0.333"),
                "Massage", new BigDecimal("100.00"), new BigDecimal("0.500"),
                new BigDecimal("50.00"), SERVICE_DATE, null, true
        );
    }
}
