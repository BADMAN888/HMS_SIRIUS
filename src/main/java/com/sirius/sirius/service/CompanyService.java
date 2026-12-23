package com.sirius.sirius.service;

import com.sirius.sirius.dto.CompanyRequest;
import com.sirius.sirius.dto.CompanyResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.mappers.CompanyMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.CompanyEntity;
import com.sirius.sirius.store.entity.billing.LegalEntityEntity;
import com.sirius.sirius.store.repository.CompanyRepository;
import com.sirius.sirius.store.repository.LegalEntityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CompanyService {

    private final CompanyRepository companyRepository;
    private final LegalEntityRepository legalEntityRepository;
    private final CompanyMapper companyMapper;
    private final HotelAccessService hotelAccess;
    private CompanyHistoryService history;
    private com.sirius.sirius.security.CurrentUser currentUser;
    private java.time.Clock clock = java.time.Clock.systemDefaultZone();
    @org.springframework.beans.factory.annotation.Autowired(required = false) public void setHistory(CompanyHistoryService h) { history = h; }
    @org.springframework.beans.factory.annotation.Autowired(required = false) public void setCurrentUser(com.sirius.sirius.security.CurrentUser u) { currentUser = u; }
    @org.springframework.beans.factory.annotation.Autowired public void setClock(java.time.Clock c) { clock = c; }

    @Transactional
    public CompanyResponse create(CompanyRequest request) {
        LegalEntityEntity legalEntity = getLegalEntity(request.legalEntityId());
        ensureLegalEntityAccess(legalEntity);
        if (companyRepository.existsByLegalEntityId(request.legalEntityId())) {
            throw new ConflictException(
                    "Компанія для цієї юрособи вже існує"
            );
        }
        CompanyEntity entity = companyMapper.toEntity(request);
        entity.setLegalEntity(legalEntity);
        var now = java.time.LocalDateTime.now(clock);
        var user = currentUser == null ? null : currentUser.getOrNull();
        entity.setCreatedBy(user); entity.setUpdatedBy(user); entity.setCreatedAt(now); entity.setUpdatedAt(now);
        CompanyEntity savedEntity = companyRepository.save(entity);

        if (history != null) history.record(savedEntity, "created", null, legalEntity.getShortName());
        return toResponse(savedEntity);
    }

    public List<CompanyResponse> findAll() {
        return companyRepository.findAll()
                .stream()
                .filter(c -> hotelAccess.isAdmin() || canAccessLegalEntity(c.getLegalEntity()))
                .map(this::toResponse)
                .toList();
    }

    public CompanyResponse findById(Long id) {
        CompanyEntity company = getCompany(id);
        ensureLegalEntityAccess(company.getLegalEntity());
        return toResponse(company);
    }

    @Transactional
    public CompanyResponse update(Long id, CompanyRequest request) {
        CompanyEntity entity = getCompany(id);
        ensureLegalEntityAccess(entity.getLegalEntity());

        LegalEntityEntity legalEntity = getLegalEntity(request.legalEntityId());
        ensureLegalEntityAccess(legalEntity);

        if (companyRepository.existsByLegalEntityIdAndIdNot(request.legalEntityId(), id)) {
            throw new ConflictException(
                    "Компанія для цієї юрособи вже існує"
            );
        }

        if (history != null) history.record(entity, "legalEntity", entity.getLegalEntity().getId(), legalEntity.getId());
        companyMapper.updateEntity(request, entity);
        entity.setLegalEntity(legalEntity);

        CompanyEntity updatedEntity = companyRepository.save(entity);

        return toResponse(updatedEntity);
    }

    @Transactional
    public void deactivate(Long id) {
        CompanyEntity entity = getCompany(id);
        ensureLegalEntityAccess(entity.getLegalEntity());
        if (history != null) history.record(entity, "active", entity.isActive(), false);
        entity.setActive(false);
        companyRepository.save(entity);
    }

    @Transactional
    public CompanyResponse updateCard(Long id, com.sirius.sirius.dto.CompanyFinanceDtos.CardUpdate request) {
        var company = getCompany(id);
        ensureLegalEntityAccess(company.getLegalEntity());
        String website = clean(request.website());
        if (website != null) {
            try {
                var uri = java.net.URI.create(website);
                if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())) || uri.getHost() == null)
                    throw new IllegalArgumentException();
            } catch (IllegalArgumentException ex) { throw new com.sirius.sirius.exception.ValidationException("Вкажіть коректний URL вебсайту"); }
        }
        var type = request.companyType() == null ? com.sirius.sirius.store.enums.CompanyType.OTHER : request.companyType();
        if (history != null) {
            history.record(company, "note", company.getNote(), request.note());
            history.record(company, "name", company.getName(), clean(request.name()));
            history.record(company, "companyType", company.getCompanyType(), type);
            history.record(company, "website", company.getWebsite(), website);
            history.record(company, "defaultLanguage", company.getDefaultLanguage(), clean(request.defaultLanguage()));
        }
        company.setNote(request.note()); company.setName(clean(request.name())); company.setCompanyType(type);
        company.setWebsite(website); company.setDefaultLanguage(clean(request.defaultLanguage()));
        return toResponse(companyRepository.save(company));
    }

    @Transactional
    public CompanyResponse activate(Long id) {
        var company = getCompany(id);
        ensureLegalEntityAccess(company.getLegalEntity());
        if (history != null) history.record(company, "active", company.isActive(), true);
        company.setActive(true);
        return toResponse(companyRepository.save(company));
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    private CompanyResponse toResponse(CompanyEntity company) {
        var response = companyMapper.toResponse(company);
        if (history == null || response.updatedByName() != null || company.getId() == null) return response;
        return history.latestEdit(company.getId())
                .map(edit -> response.withLastEditor(edit.getUserName(), edit.getChangedAt()))
                .orElse(response);
    }

    private CompanyEntity getCompany(Long id) {
        return companyRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Компанію з ID " + id + " не знайдено"
                ));
    }

    private LegalEntityEntity getLegalEntity(Long id) {
        return legalEntityRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Юрособу з ID " + id + " не знайдено"
                ));
    }

    private void ensureLegalEntityAccess(LegalEntityEntity legalEntity) {
        if (hotelAccess.isAdmin()) return;
        if (!canAccessLegalEntity(legalEntity)) {
            throw new ForbiddenException("Немає доступу до цього ресурсу");
        }
    }

    private boolean canAccessLegalEntity(LegalEntityEntity legalEntity) {
        if (legalEntity == null || legalEntity.getHotels() == null) return false;
        return legalEntity.getHotels().stream()
                .anyMatch(h -> h != null && hotelAccess.canAccessHotel(h.getId()));
    }
}
