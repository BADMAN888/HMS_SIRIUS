package com.sirius.sirius.service.billing;

import com.sirius.sirius.document.service.ReportDocumentService;
import com.sirius.sirius.dto.FolioDocumentRequest;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.store.entity.billing.*;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.repository.FolioDocumentRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.LegalEntityBankAccountRepository;
import com.sirius.sirius.security.HotelAccessService;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class FolioDocumentServiceTest {
    private final FolioDocumentRepository documents = mock(FolioDocumentRepository.class);
    private final FolioRepository folios = mock(FolioRepository.class);
    private final HotelAccessService access = mock(HotelAccessService.class);
    private final LegalEntityBankAccountRepository banks = mock(LegalEntityBankAccountRepository.class);
    private final FolioDocumentService service = new FolioDocumentService(documents, folios, banks, access,
            mock(ReportDocumentService.class), Clock.fixed(Instant.parse("2026-12-09T12:00:00Z"), ZoneOffset.UTC),
            mock(LedgerService.class));

    @Test
    void issuesSnapshotOfActiveAccruals() {
        var hotel = new HotelEntity(); hotel.setId(1L);
        var seller = new LegalEntityEntity(); seller.setId(3L); seller.setFullName("Hotel LLC"); seller.setEdrpou("12345678");
        var line = AccrualEntity.builder().name("Accommodation").serviceDate(LocalDate.of(2026, 12, 9))
                .quantity(new BigDecimal("2")).unitPrice(new BigDecimal("120"))
                .netAmount(new BigDecimal("200")).taxAmount(new BigDecimal("40"))
                .amount(new BigDecimal("240")).build();
        var folio = FolioEntity.builder().id(2L).hotel(hotel).serviceProvider(seller)
                .totalAmount(new BigDecimal("240")).accruals(List.of(line)).build();
        when(folios.findByIdForUpdate(2L)).thenReturn(Optional.of(folio));
        when(access.canAccessHotel(1L)).thenReturn(true);
        when(documents.save(any())).thenAnswer(call -> {
            FolioDocumentEntity doc = call.getArgument(0); doc.setId(10L); return doc;
        });
        var result = service.issue(new FolioDocumentRequest(2L, "Guest", null, null));
        assertThat(result.id()).isEqualTo(10L);
        assertThat(result.netAmount()).isEqualByComparingTo("200");
        assertThat(result.taxAmount()).isEqualByComparingTo("40");
        assertThat(result.lines()).hasSize(1);
        line.setAmount(BigDecimal.ZERO);
        assertThat(result.lines().getFirst().amount()).isEqualByComparingTo("240");
    }

    @Test
    void rejectsDuplicateIssuedDocument() {
        var hotel = new HotelEntity(); hotel.setId(1L);
        var folio = FolioEntity.builder().id(2L).hotel(hotel).serviceProvider(new LegalEntityEntity()).build();
        when(folios.findByIdForUpdate(2L)).thenReturn(Optional.of(folio));
        when(access.canAccessHotel(1L)).thenReturn(true);
        when(documents.existsByFolioIdAndStatus(2L, "ISSUED")).thenReturn(true);
        assertThatThrownBy(() -> service.issue(new FolioDocumentRequest(2L, "Guest", null, null)))
                .isInstanceOf(ConflictException.class);
        verify(documents, never()).save(any());
    }
}
