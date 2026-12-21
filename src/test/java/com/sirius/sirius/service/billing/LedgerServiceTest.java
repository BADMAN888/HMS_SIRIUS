package com.sirius.sirius.service.billing;
import com.sirius.sirius.dto.LedgerDtos.*;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.*;
import com.sirius.sirius.store.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LedgerServiceTest {
    final LedgerAccountRepository accounts=mock(LedgerAccountRepository.class);
    final LedgerSettingsRepository settings=mock(LedgerSettingsRepository.class);
    final JournalEntryRepository entries=mock(JournalEntryRepository.class);
    final JournalLineRepository lines=mock(JournalLineRepository.class);
    final LegalEntityRepository entities=mock(LegalEntityRepository.class);
    final HotelAccessService access=mock(HotelAccessService.class);
    final LedgerService service=new LedgerService(accounts,settings,entries,lines,entities,access,
            mock(FolioDocumentRepository.class),Clock.fixed(Instant.parse("2026-12-09T12:00:00Z"),ZoneOffset.UTC));
    @BeforeEach void setup() {
        when(access.canAccessHotel(1L)).thenReturn(true);
        when(entities.existsByIdAndHotels_Id(2L,1L)).thenReturn(true);
        when(entities.findByIdForUpdate(2L)).thenReturn(Optional.of(new LegalEntityEntity()));
        for(long id=3;id<=4;id++){
            var a=new LedgerAccountEntity();a.setId(id);a.setLegalEntityId(2L);a.setCode(""+id);a.setActive(true);
            when(accounts.findById(id)).thenReturn(Optional.of(a));
        }
        when(settings.findById(2L)).thenReturn(Optional.empty());
    }
    private LineRequest line(long account,String debit,String credit){
        return new LineRequest(account,new BigDecimal(debit),new BigDecimal(credit));
    }
    @Test void postsBalancedEntry() {
        when(entries.save(any())).thenAnswer(c->{JournalEntryEntity e=c.getArgument(0);e.setId(9L);return e;});
        var result=service.post(1L,new EntryRequest(2L,LocalDate.of(2026,12,9),"Sale",
                List.of(line(3,"120.00","0"),line(4,"0","120.00"))));
        assertThat(result.id()).isEqualTo(9L);
        verify(lines,times(2)).save(any());
    }
    @Test void rejectsUnbalancedEntry() {
        assertThatThrownBy(()->service.post(1L,new EntryRequest(2L,LocalDate.of(2026,12,9),"Sale",
                List.of(line(3,"120","0"),line(4,"0","119"))))).isInstanceOf(ValidationException.class);
        verify(entries,never()).save(any());
    }
    @Test void rejectsClosedPeriod() {
        var s=new LedgerSettingsEntity();s.setClosedThrough(LocalDate.of(2026,12,9));
        when(settings.findById(2L)).thenReturn(Optional.of(s));
        assertThatThrownBy(()->service.post(1L,new EntryRequest(2L,LocalDate.of(2026,12,9),"Sale",
                List.of(line(3,"1","0"),line(4,"0","1"))))).isInstanceOf(com.sirius.sirius.exception.ConflictException.class);
    }
}
