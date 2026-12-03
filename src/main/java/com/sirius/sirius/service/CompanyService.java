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
        CompanyEntity savedEntity = companyRepository.save(entity);

        return companyMapper.toResponse(savedEntity);
    }

    public List<CompanyResponse> findAll() {
        return companyRepository.findAll()
                .stream()
                .filter(c -> hotelAccess.isAdmin() || canAccessLegalEntity(c.getLegalEntity()))
                .map(companyMapper::toResponse)
                .toList();
    }

    public CompanyResponse findById(Long id) {
        CompanyEntity company = getCompany(id);
        ensureLegalEntityAccess(company.getLegalEntity());
        return companyMapper.toResponse(company);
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

        companyMapper.updateEntity(request, entity);
        entity.setLegalEntity(legalEntity);

        CompanyEntity updatedEntity = companyRepository.save(entity);

        return companyMapper.toResponse(updatedEntity);
    }

    @Transactional
    public void deactivate(Long id) {
        CompanyEntity entity = getCompany(id);
        ensureLegalEntityAccess(entity.getLegalEntity());
        entity.setActive(false);
        companyRepository.save(entity);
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
