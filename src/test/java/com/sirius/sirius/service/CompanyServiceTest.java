package com.sirius.sirius.service;

import com.sirius.sirius.dto.CompanyResponse;
import com.sirius.sirius.mappers.CompanyMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.CompanyEntity;
import com.sirius.sirius.store.entity.billing.CompanyHistoryEntity;
import com.sirius.sirius.store.repository.CompanyRepository;
import com.sirius.sirius.store.repository.LegalEntityRepository;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class CompanyServiceTest {
    private final CompanyRepository companies = mock(CompanyRepository.class);
    private final CompanyMapper mapper = mock(CompanyMapper.class);
    private final HotelAccessService access = mock(HotelAccessService.class);
    private final CompanyHistoryService history = mock(CompanyHistoryService.class);
    private final CompanyService service = new CompanyService(companies, mock(LegalEntityRepository.class), mapper, access);

    @Test
    void usesLastRecordedEditWhenCompanyHasNoEditor() {
        service.setHistory(history);
        var company = mock(CompanyEntity.class);
        when(company.getId()).thenReturn(12L);
        when(companies.findById(12L)).thenReturn(Optional.of(company));
        when(access.isAdmin()).thenReturn(true);
        var response = new CompanyResponse(12L, null, null, null, null, null, null, null,
                true, null, null, null, null, null, null, null, null, null, null, null);
        when(mapper.toResponse(company)).thenReturn(response);
        var edit = new CompanyHistoryEntity();
        var time = LocalDateTime.of(2026, 12, 20, 12, 30);
        edit.setUserName("Олена Коваль");
        edit.setChangedAt(time);
        when(history.latestEdit(12L)).thenReturn(Optional.of(edit));

        var result = service.findById(12L);
        assertThat(result.updatedByName()).isEqualTo("Олена Коваль");
        assertThat(result.companyUpdatedAt()).isEqualTo(time);
    }
}
