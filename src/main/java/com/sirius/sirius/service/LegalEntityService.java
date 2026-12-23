package com.sirius.sirius.service;

import com.sirius.sirius.dto.LegalEntityRequest;
import com.sirius.sirius.dto.LegalEntityResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.mappers.LegalEntityMapper;
import com.sirius.sirius.store.entity.billing.LegalEntityEntity;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.LegalEntityRepository;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.exception.ForbiddenException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LegalEntityService {

    private final LegalEntityRepository legalEntityRepository;
    private final HotelRepository hotelRepository;
    private final LegalEntityMapper legalEntityMapper;
    private final HotelAccessService hotelAccess;
    private CompanyHistoryService companyHistory;
    @org.springframework.beans.factory.annotation.Autowired(required = false) public void setCompanyHistory(CompanyHistoryService history) { this.companyHistory = history; }

    @Transactional
    public LegalEntityResponse create(LegalEntityRequest request) {
        if (!hotelAccess.isAdmin()) throw new ForbiddenException("No access");
        if (legalEntityRepository.existsByEdrpou(request.edrpou())) {
            throw new ConflictException("Legal entity with this EDRPOU already exists");
        }
        return legalEntityMapper.toResponse(
                legalEntityRepository.save(legalEntityMapper.toEntity(request))
        );
    }

    public List<LegalEntityResponse> findAll() {
        if (hotelAccess.isAdmin()) {
            return legalEntityRepository.findAll().stream().map(legalEntityMapper::toResponse).toList();
        }
        Long hotelId = hotelAccess.currentHotelId();
        if (hotelId == null) return List.of();
        return legalEntityRepository.findAllByHotels_Id(hotelId).stream().map(legalEntityMapper::toResponse).toList();
    }

    public LegalEntityResponse findById(Long id) {
        LegalEntityEntity entity = getLegalEntity(id);
        ensureAccess(entity);
        return legalEntityMapper.toResponse(entity);
    }

    public List<LegalEntityResponse> findByHotelId(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) throw new ForbiddenException("No access to hotel");
        if (!hotelRepository.existsById(hotelId)) {
            throw new NotFoundException("Hotel with id " + hotelId + " not found");
        }
        return legalEntityRepository.findAllByHotels_Id(hotelId).stream()
                .map(legalEntityMapper::toResponse)
                .toList();
    }

    @Transactional
    public LegalEntityResponse update(Long id, LegalEntityRequest request) {
        if (!hotelAccess.isAdmin()) throw new ForbiddenException("No access");
        LegalEntityEntity entity = getLegalEntity(id);
        if (legalEntityRepository.existsByEdrpouAndIdNot(request.edrpou(), id)) {
            throw new ConflictException("Legal entity with this EDRPOU already exists");
        }
        var before = companyHistory == null ? null : companyHistory.snapshot(entity);
        legalEntityMapper.updateEntity(request, entity);
        var saved = legalEntityRepository.save(entity);
        if (companyHistory != null) companyHistory.legalChanged(id, before, saved);
        return legalEntityMapper.toResponse(saved);
    }

    @Transactional
    public void deactivate(Long id) {
        if (!hotelAccess.isAdmin()) throw new ForbiddenException("No access");
        LegalEntityEntity entity = getLegalEntity(id);
        entity.setActive(false);
        legalEntityRepository.save(entity);
    }

    @Transactional
    public void activate(Long id) {
        if (!hotelAccess.isAdmin()) throw new ForbiddenException("No access");
        LegalEntityEntity entity = getLegalEntity(id);
        entity.setActive(true);
        legalEntityRepository.save(entity);
    }

    private void ensureAccess(LegalEntityEntity entity) {
        if (hotelAccess.isAdmin()) return;
        Long hotelId = hotelAccess.currentHotelId();
        boolean ok = hotelId != null && entity.getHotels() != null
                && entity.getHotels().stream().anyMatch(h -> h != null && hotelId.equals(h.getId()));
        if (!ok) throw new ForbiddenException("No access");
    }

    private LegalEntityEntity getLegalEntity(Long id) {
        return legalEntityRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Юридичну особу з ID " + id + " не знайдено"
                ));
    }
}
