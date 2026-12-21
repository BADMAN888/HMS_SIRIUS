package com.sirius.sirius.service.reservation;

import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.AccrualSource;
import com.sirius.sirius.store.enums.FolioStatus;
import com.sirius.sirius.store.repository.AccrualRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.ReservationRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReservationChargeRecalculationServiceTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-05T12:00:00Z"),
            ZoneOffset.UTC
    );
    private static final LocalDate TODAY = LocalDate.of(2026, 1, 5);

    private final ReservationRepository reservationRepository =
            mock(ReservationRepository.class);
    private final AccrualRepository accrualRepository = mock(AccrualRepository.class);
    private final FolioRepository folioRepository = mock(FolioRepository.class);
    private final ReservationAccrualService accrualService =
            mock(ReservationAccrualService.class);
    private final ReservationChargeRecalculationService service =
            new ReservationChargeRecalculationService(
                    reservationRepository,
                    accrualRepository,
                    folioRepository,
                    accrualService,
                    CLOCK
            );

    @Test
    void overpaymentCheckMustIgnorePreviouslyReversedAccruals() {
        ReservationEntity reservation = reservation(42L);
        FolioEntity folio = folio(10L, "100.00");
        AccrualEntity historicalReversed = accrual(
                1L, reservation, folio, "500.00",
                LocalDate.of(2026, 1, 1), true, AccrualSource.AUTOMATIC
        );
        AccrualEntity current = accrual(
                2L, reservation, folio, "100.00", TODAY, false,
                AccrualSource.AUTOMATIC
        );

        when(reservationRepository.findByIdForUpdate(42L))
                .thenReturn(Optional.of(reservation));
        when(accrualRepository.findAllByReservationId(42L))
                .thenReturn(List.of(historicalReversed, current));
        when(folioRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(folio));
        when(accrualRepository.findAllByFolioId(10L))
                .thenReturn(List.of(historicalReversed, current));

        assertThatThrownBy(() -> service.recalculate(reservation))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("overpayment");

        verify(accrualRepository, never()).saveAllAndFlush(any());
        verify(accrualService, never()).createFromDate(any(), any());
    }

    @Test
    void cancellationDoesNotRefundOrReversePaidChargesAutomatically() {
        ReservationEntity reservation = reservation(42L);
        FolioEntity folio = folio(10L, "100.00");
        AccrualEntity original = accrual(1L, reservation, folio, "100.00", TODAY, false, AccrualSource.AUTOMATIC);
        when(reservationRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(reservation));
        when(accrualRepository.findAllByReservationId(42L)).thenReturn(List.of(original));
        when(folioRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(folio));
        when(accrualRepository.findAllByFolioId(10L)).thenReturn(List.of(original));

        assertThatThrownBy(() -> service.reverseAllCharges(42L))
                .isInstanceOf(ConflictException.class).hasMessageContaining("overpayment");
        assertThat(original.isReversed()).isFalse();
    }

    @Test
    void closedFolioBlocksRecalculation() {
        ReservationEntity reservation = reservation(42L);
        FolioEntity folio = folio(10L, "0.00");
        folio.setStatus(FolioStatus.CLOSED);
        AccrualEntity original = accrual(1L, reservation, folio, "100.00", TODAY, false, AccrualSource.AUTOMATIC);
        when(reservationRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(reservation));
        when(accrualRepository.findAllByReservationId(42L)).thenReturn(List.of(original));
        when(folioRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(folio));

        assertThatThrownBy(() -> service.recalculate(reservation)).isInstanceOf(ConflictException.class);
        assertThat(original.isReversed()).isFalse();
        verify(accrualService, never()).createFromDate(any(), any());
    }

    @Test
    void replacementsReturnToTheOriginalOpenFolio() {
        ReservationEntity reservation = reservation(42L);
        FolioEntity folio = folio(10L, "0.00");
        AccrualEntity original = accrual(1L, reservation, folio, "100.00", TODAY, false, AccrualSource.AUTOMATIC);
        AccrualEntity replacement = accrual(2L, reservation, null, "120.00", TODAY, false, AccrualSource.AUTOMATIC);
        when(reservationRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(reservation));
        when(accrualRepository.findAllByReservationId(42L))
                .thenReturn(List.of(original), List.of(original, replacement));
        when(folioRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(folio));
        when(accrualRepository.findAllByFolioId(10L)).thenReturn(List.of(original, replacement));

        service.recalculate(reservation);

        assertThat(original.isReversed()).isTrue();
        assertThat(replacement.getFolio()).isSameAs(folio);
        assertThat(folio.getTotalAmount()).isEqualByComparingTo("120.00");
        verify(accrualRepository).save(replacement);
    }

    @Test
    void recalculationReversesOnlyAccrualsFromTodayAndRecreatesThem() {
        ReservationEntity reservation = reservation(42L);
        FolioEntity folio = folio(10L, "40.00");
        AccrualEntity manualCharge = accrual(
                1L, reservation, folio, "50.00",
                LocalDate.of(2026, 1, 4), false, AccrualSource.MANUAL
        );
        AccrualEntity current = accrual(
                2L, reservation, folio, "100.00", TODAY, false,
                AccrualSource.AUTOMATIC
        );

        when(reservationRepository.findByIdForUpdate(42L))
                .thenReturn(Optional.of(reservation));
        when(accrualRepository.findAllByReservationId(42L))
                .thenReturn(List.of(manualCharge, current));
        when(folioRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(folio));
        when(accrualRepository.findAllByFolioId(10L))
                .thenReturn(List.of(manualCharge, current));

        service.recalculate(reservation);

        assertThat(current.isReversed()).isTrue();
        assertThat(manualCharge.isReversed()).isFalse();
        assertThat(folio.getTotalAmount()).isEqualByComparingTo("50.00");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<AccrualEntity>> reversed =
                ArgumentCaptor.forClass(List.class);
        verify(accrualRepository).saveAllAndFlush(reversed.capture());
        assertThat(reversed.getValue()).containsExactly(current);
        verify(accrualService).createFromDate(reservation, TODAY);
        verify(folioRepository).save(folio);
    }

    @Test
    void recalculationLeavesPastAccrualsAndOnlyReversesCurrentPeriod() {
        ReservationEntity reservation = reservation(42L);
        AccrualEntity past = accrual(
                1L, reservation, null, "50.00",
                LocalDate.of(2026, 1, 2), false, AccrualSource.AUTOMATIC
        );
        AccrualEntity current = accrual(
                2L, reservation, null, "60.00",
                LocalDate.of(2026, 1, 6), false, AccrualSource.AUTOMATIC
        );

        when(reservationRepository.findByIdForUpdate(42L))
                .thenReturn(Optional.of(reservation));
        when(accrualRepository.findAllByReservationId(42L))
                .thenReturn(List.of(past, current));

        service.recalculate(reservation);

        assertThat(past.isReversed()).isFalse();
        assertThat(current.isReversed()).isTrue();
        verify(accrualRepository).saveAllAndFlush(List.of(current));
        verify(accrualService).createFromDate(reservation, TODAY);
    }

    @Test
    void recalculationWithoutCurrentAccrualsOnlyCreatesFromToday() {
        ReservationEntity reservation = reservation(42L);
        AccrualEntity past = accrual(
                1L, reservation, null, "50.00",
                LocalDate.of(2026, 1, 2), false, AccrualSource.AUTOMATIC
        );

        when(reservationRepository.findByIdForUpdate(42L))
                .thenReturn(Optional.of(reservation));
        when(accrualRepository.findAllByReservationId(42L))
                .thenReturn(List.of(past));

        service.recalculate(reservation);

        verify(accrualService).createFromDate(reservation, TODAY);
        verify(accrualRepository, never()).saveAllAndFlush(any());
        verify(folioRepository, never()).findByIdForUpdate(any());
    }

    @Test
    void reverseAllChargesReversesOnlyActiveRowsAndRecalculatesFolio() {
        ReservationEntity reservation = reservation(42L);
        FolioEntity folio = folio(10L, "0.00");
        AccrualEntity active = accrual(
                1L, reservation, folio, "100.00",
                LocalDate.of(2026, 1, 4), false, AccrualSource.AUTOMATIC
        );
        AccrualEntity alreadyReversed = accrual(
                2L, reservation, folio, "50.00",
                LocalDate.of(2026, 1, 3), true, AccrualSource.AUTOMATIC
        );

        when(reservationRepository.findByIdForUpdate(42L))
                .thenReturn(Optional.of(reservation));
        when(accrualRepository.findAllByReservationId(42L))
                .thenReturn(List.of(active, alreadyReversed));
        when(folioRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(folio));
        when(accrualRepository.findAllByFolioId(10L))
                .thenReturn(List.of(active, alreadyReversed));

        service.reverseAllCharges(42L);

        assertThat(active.isReversed()).isTrue();
        assertThat(folio.getTotalAmount()).isEqualByComparingTo("0.00");
        verify(accrualRepository).saveAllAndFlush(List.of(active));
        verify(folioRepository).save(folio);
    }

    private ReservationEntity reservation(Long id) {
        ReservationEntity reservation = new ReservationEntity();
        reservation.setId(id);
        return reservation;
    }

    private FolioEntity folio(Long id, String paidAmount) {
        FolioEntity folio = new FolioEntity();
        folio.setId(id);
        folio.setStatus(FolioStatus.OPEN);
        folio.setPaidAmount(new BigDecimal(paidAmount));
        folio.setTotalAmount(BigDecimal.ZERO);
        return folio;
    }

    private AccrualEntity accrual(
            Long id,
            ReservationEntity reservation,
            FolioEntity folio,
            String amount,
            LocalDate serviceDate,
            boolean reversed,
            AccrualSource source
    ) {
        return AccrualEntity.builder()
                .id(id)
                .reservation(reservation)
                .folio(folio)
                .source(source)
                .name("Charge " + id)
                .unitPrice(new BigDecimal(amount))
                .quantity(BigDecimal.ONE)
                .amount(new BigDecimal(amount))
                .serviceDate(serviceDate)
                .accruedAt(LocalDateTime.of(2026, 1, 1, 12, 0))
                .reversed(reversed)
                .build();
    }
}
