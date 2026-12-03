package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.FacilityRequest;
import com.sirius.sirius.dto.FacilityResponse;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.mappers.FacilityMapper;
import com.sirius.sirius.store.entity.billing.FacilityEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.enums.TaxStatus;
import com.sirius.sirius.store.repository.FacilityRepository;
import com.sirius.sirius.store.repository.HotelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FacilityService {

    private final FacilityRepository facilityRepository;
    private final HotelRepository hotelRepository;
    private final FacilityMapper facilityMapper;
    private final com.sirius.sirius.security.HotelAccessService hotelAccess;

    @Transactional
    public FacilityResponse create(FacilityRequest request) {
        validateFacility(request);

        HotelEntity hotel = getHotel(request.hotelId());
        requireHotelAccess(hotel.getId());

        FacilityEntity facility = facilityMapper.toEntity(request);
        facility.setHotel(hotel);

        return facilityMapper.toResponse(
                facilityRepository.save(facility)
        );
    }

    public FacilityResponse getById(Long id) {
        return facilityMapper.toResponse(getFacility(id));
    }

    public List<FacilityResponse> getAllByHotelId(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) throw new ForbiddenException("No access to hotel");
        ensureHotelExists(hotelId);

        return facilityRepository.findAllByHotelId(hotelId)
                .stream()
                .map(facilityMapper::toResponse)
                .toList();
    }

    public List<FacilityResponse> getActiveByHotelId(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) throw new ForbiddenException("No access to hotel");
        ensureHotelExists(hotelId);

        return facilityRepository.findAllByHotelIdAndActiveTrue(hotelId)
                .stream()
                .map(facilityMapper::toResponse)
                .toList();
    }

    @Transactional
    public FacilityResponse update(Long id, FacilityRequest request) {
        FacilityEntity facility = getFacility(id);

        validateFacility(request);

        if (!facility.getHotel().getId().equals(request.hotelId())) {
            throw new ValidationException(
                    "Не можна змінювати готель для вже створеної послуги"
            );
        }

        facilityMapper.updateEntity(request, facility);

        return facilityMapper.toResponse(
                facilityRepository.save(facility)
        );
    }

    @Transactional
    public FacilityResponse deactivate(Long id) {
        FacilityEntity facility = getFacility(id);

        facility.setActive(false);

        return facilityMapper.toResponse(
                facilityRepository.save(facility)
        );
    }

    @Transactional
    public FacilityResponse activate(Long id) {
        FacilityEntity facility = getFacility(id);

        facility.setActive(true);

        return facilityMapper.toResponse(
                facilityRepository.save(facility)
        );
    }

    private void validateFacility(FacilityRequest request) {
        if (request == null) {
            throw new ValidationException(
                    "Дані послуги повинні бути вказані"
            );
        }

        if (request.hotelId() == null) {
            throw new ValidationException(
                    "Необхідно вказати готель"
            );
        }

        if (request.type() == null) {
            throw new ValidationException(
                    "Тип послуги повинен бути вказаний"
            );
        }

        if (request.type() != FacilityType.TOURIST_TAX
                && request.taxStatus() != null) {
            throw new ValidationException(
                    "Лише туристичний збір може мати податковий статус"
            );
        }

        if (request.type() == FacilityType.TOURIST_TAX
                && request.taxStatus() != TaxStatus.RESIDENT
                && request.taxStatus() != TaxStatus.NON_RESIDENT) {
            throw new ValidationException(
                    "Для туристичного збору необхідно вказати RESIDENT або NON_RESIDENT"
            );
        }
    }

    private FacilityEntity getFacility(Long id) {
        FacilityEntity facility = facilityRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Послугу з ID " + id + " не знайдено"
                ));
        requireHotelAccess(facility.getHotel().getId());
        return facility;
    }

    private void requireHotelAccess(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) throw new ForbiddenException("No access to hotel");
    }

    private HotelEntity getHotel(Long id) {
        return hotelRepository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Готель з ID " + id + " не знайдено"
                ));
    }

    private void ensureHotelExists(Long hotelId) {
        if (!hotelRepository.existsById(hotelId)) {
            throw new NotFoundException(
                    "Готель з ID " + hotelId + " не знайдено"
            );
        }
    }
}
