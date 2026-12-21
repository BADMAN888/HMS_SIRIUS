package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.AccrualRequest;
import com.sirius.sirius.dto.AccrualResponse;
import com.sirius.sirius.dto.FacilityPriceResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.mappers.AccrualMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.FacilityEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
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
import java.util.ArrayList;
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

class AccrualServiceTest {

    private static final LocalDate SERVICE_DATE = LocalDate.of(2026, 2, 1);

    private final AccrualRepository accrualRepository = mock(AccrualRepository.class);
    private final FolioRepository folioRepository = mock(FolioRepository.class);
    private final ReservationRepository reservationRepository = mock(ReservationRepository.class);
    private final ServiceComponentRepository componentRepository =
            mock(ServiceComponentRepository.class);
    private final CustomerRepository customerRepository = mock(CustomerRepository.class);
    private final FacilityRepository facilityRepository = mock(FacilityRepository.class);
    private final FacilityPriceService facilityPriceService = mock(FacilityPriceService.class);
    private final AccrualMapper accrualMapper = mock(AccrualMapper.class);
    private final HotelAccessService hotelAccess = mock(HotelAccessService.class);
    private final AccrualIdempotencyService idempotencyService =
            mock(AccrualIdempotencyService.class);
    private final AccrualService service = new AccrualService(
            accrualRepository,
            folioRepository,
            reservationRepository,
            componentRepository,
            customerRepository,
            facilityRepository,
            facilityPriceService,
            accrualMapper,
            hotelAccess,
            Clock.systemUTC(),
            idempotencyService,
            new TaxCalculationService()
    );

    @Test
    void createRoundsQuantityBeforeCalculatingAndStoringAmount() {
        FacilityEntity facility = facility(11L);
        when(facilityRepository.findById(11L)).thenReturn(Optional.of(facility));
        when(componentRepository.findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(11L))
                .thenReturn(List.of());
        when(idempotencyService.findExisting(eq(7L), eq("key-1"), anyString()))
                .thenReturn(null);
        when(facilityPriceService.getPriceForDate(11L, SERVICE_DATE))
                .thenReturn(price("33.33"));
        when(accrualRepository.save(any(AccrualEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.create(request("1.235", "key-1"));

        ArgumentCaptor<AccrualEntity> saved = ArgumentCaptor.forClass(AccrualEntity.class);
        verify(accrualRepository).save(saved.capture());
        assertThat(saved.getValue().getQuantity()).isEqualByComparingTo("1.235");
        assertThat(saved.getValue().getAmount()).isEqualByComparingTo("41.16");
        assertThat(saved.getValue().getHotel().getId()).isEqualTo(7L);
    }

    @Test
    void createRejectsQuantityWithMoreThanThreeDecimalPlaces() {
        FacilityEntity facility = facility(11L);
        when(facilityRepository.findById(11L)).thenReturn(Optional.of(facility));
        when(componentRepository.findAllByParentFacilityIdAndActiveTrueOrderBySortOrderAscIdAsc(11L))
                .thenReturn(List.of());
        when(idempotencyService.findExisting(eq(7L), eq("key-2"), anyString()))
                .thenReturn(null);
        when(facilityPriceService.getPriceForDate(11L, SERVICE_DATE))
                .thenReturn(price("10.00"));

        assertThatThrownBy(() -> service.create(request("1.2345", "key-2")))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("трьох знаків");

        verify(accrualRepository, never()).save(any());
    }

    @Test
    void createReplaysExistingAccrualForSameIdempotencyKey() {
        FacilityEntity facility = facility(11L);
        AccrualEntity existing = AccrualEntity.builder().id(99L).build();
        AccrualResponse expected = response(99L);
        when(facilityRepository.findById(11L)).thenReturn(Optional.of(facility));
        when(idempotencyService.findExisting(eq(7L), eq("key-3"), anyString()))
                .thenReturn(List.of(existing));
        when(accrualMapper.toResponse(existing)).thenReturn(expected);

        AccrualResponse result = service.create(request("1", "key-3"));

        assertThat(result).isSameAs(expected);
        verify(accrualRepository, never()).save(any());
        verify(facilityPriceService, never()).getPriceForDate(any(), any());
    }

    @Test
    void cancelRejectsWhenFolioWouldBecomeOverpaid() {
        FolioEntity folio = folio("100.00");
        AccrualEntity accrual = accrual(5L, folio, "100.00");
        when(accrualRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(accrual));
        when(folioRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(folio));

        assertThatThrownBy(() -> service.cancel(5L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("меншою за сплачену");

        assertThat(accrual.isReversed()).isFalse();
        verify(accrualRepository, never()).save(any());
    }

    @Test
    void cancelReversesAccrualAndRecalculatesFolioTotal() {
        FolioEntity folio = folio("0.00");
        AccrualEntity accrual = accrual(5L, folio, "100.00");
        folio.setAccruals(new ArrayList<>(List.of(accrual)));
        when(accrualRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(accrual));
        when(folioRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(folio));

        service.cancel(5L);

        assertThat(accrual.isReversed()).isTrue();
        assertThat(folio.getTotalAmount()).isEqualByComparingTo("0.00");
        verify(accrualRepository).save(accrual);
        verify(folioRepository).save(folio);
    }

    @Test
    void reactivateRejectsAccrualThatIsNotReversed() {
        FolioEntity folio = folio("0.00");
        AccrualEntity accrual = accrual(5L, folio, "100.00");
        when(accrualRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(accrual));

        assertThatThrownBy(() -> service.reactivate(5L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("не є анульованим");

        verify(accrualRepository, never()).save(any());
        verify(folioRepository, never()).save(any());
    }

    @Test
    void reactivateRestoresReversedAccrualAndFolioTotal() {
        FolioEntity folio = folio("0.00");
        AccrualEntity accrual = accrual(5L, folio, "100.00");
        accrual.setReversed(true);
        folio.setAccruals(new ArrayList<>(List.of(accrual)));
        when(accrualRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(accrual));
        when(folioRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(folio));

        service.reactivate(5L);

        assertThat(accrual.isReversed()).isFalse();
        assertThat(folio.getTotalAmount()).isEqualByComparingTo("100.00");
        verify(accrualRepository).save(accrual);
        verify(folioRepository).save(folio);
    }

    @Test
    void deleteRejectsAccrualBoundToFolio() {
        FolioEntity folio = folio("0.00");
        AccrualEntity accrual = accrual(5L, folio, "100.00");
        when(accrualRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(accrual));

        assertThatThrownBy(() -> service.delete(5L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Folio");

        verify(accrualRepository, never()).delete(any());
    }

    @Test
    void deleteRemovesUnboundAccrual() {
        AccrualEntity accrual = accrual(5L, null, "100.00");
        when(accrualRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(accrual));

        service.delete(5L);

        verify(accrualRepository).delete(accrual);
    }

    private AccrualRequest request(String quantity, String key) {
        return new AccrualRequest(
                11L, null, null, null, SERVICE_DATE,
                new BigDecimal(quantity), key
        );
    }

    private FacilityEntity facility(Long id) {
        HotelEntity hotel = new HotelEntity();
        hotel.setId(7L);
        return FacilityEntity.builder()
                .id(id)
                .hotel(hotel)
                .name("Breakfast")
                .unit("service")
                .active(true)
                .build();
    }

    private FacilityPriceResponse price(String value) {
        return new FacilityPriceResponse(
                1L, 11L, "Breakfast", new BigDecimal(value),
                LocalDate.of(2020, 1, 1), null
        );
    }

    private AccrualResponse response(Long id) {
        return new AccrualResponse(
                id, 7L, null, null, null, 11L, null, null,
                false, null, null, null, "Breakfast",
                new BigDecimal("10.00"), BigDecimal.ONE,
                new BigDecimal("10.00"), SERVICE_DATE, null, true
        );
    }

    private FolioEntity folio(String paidAmount) {
        FolioEntity folio = new FolioEntity();
        folio.setId(10L);
        folio.setStatus(FolioStatus.OPEN);
        folio.setPaidAmount(new BigDecimal(paidAmount));
        folio.setTotalAmount(new BigDecimal("100.00"));
        return folio;
    }

    private AccrualEntity accrual(Long id, FolioEntity folio, String amount) {
        return AccrualEntity.builder()
                .id(id)
                .folio(folio)
                .name("Charge")
                .unitPrice(new BigDecimal(amount))
                .quantity(BigDecimal.ONE)
                .amount(new BigDecimal(amount))
                .serviceDate(SERVICE_DATE)
                .build();
    }
}
