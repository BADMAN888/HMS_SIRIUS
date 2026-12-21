package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.FacilityRequest;
import com.sirius.sirius.dto.FacilityResponse;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.mappers.FacilityMapper;
import com.sirius.sirius.store.entity.billing.FacilityEntity;
import com.sirius.sirius.store.entity.billing.TaxRateEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.enums.ServiceCategory;
import com.sirius.sirius.store.enums.TaxStatus;
import com.sirius.sirius.store.repository.FacilityRepository;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.TaxRateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FacilityService {

    private final FacilityRepository facilityRepository;
    private final HotelRepository hotelRepository;
    private final TaxRateRepository taxRateRepository;
    private final FacilityMapper facilityMapper;
    private final com.sirius.sirius.security.HotelAccessService hotelAccess;

    @Transactional
    public FacilityResponse create(FacilityRequest request) {
        if (request != null && (request.type() == FacilityType.TAX || request.type() == FacilityType.TOURIST_TAX))
            throw new ValidationException("Створюйте податки у вкладці «Бухгалтерія»");
        request = normalize(request);
        validateFacility(request);

        HotelEntity hotel = getHotel(request.hotelId());
        requireHotelAccess(hotel.getId());

        FacilityEntity facility = facilityMapper.toEntity(request);
        facility.setHotel(hotel);
        facility.setTaxRates(resolveTaxRates(hotel.getId(), request.taxRateIds()));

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
        if (request != null && (request.type() == FacilityType.TAX || request.type() == FacilityType.TOURIST_TAX)
                && !facility.isTouristTax() && facility.getType() != FacilityType.TAX)
            throw new ValidationException("Створюйте податки у вкладці «Бухгалтерія»");

        request = normalize(request);
        validateFacility(request);

        if (!facility.getHotel().getId().equals(request.hotelId())) {
            throw new ValidationException(
                    "Не можна змінювати готель для вже створеної послуги"
            );
        }

        facilityMapper.updateEntity(request, facility);
        if (request.taxRateIds() != null) {
            facility.setTaxRates(resolveTaxRates(facility.getHotel().getId(), request.taxRateIds()));
        } else if (request.type() == FacilityType.TAX) {
            facility.getTaxRates().clear();
        }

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

    private FacilityRequest normalize(FacilityRequest request) {
        if (request == null) return null;
        if (request.type() == FacilityType.TOURIST_TAX) {
            return new FacilityRequest(request.hotelId(), request.name(), request.description(), request.unit(),
                    request.active(), FacilityType.TAX, request.taxStatus(), null, null);
        }
        return new FacilityRequest(request.hotelId(), request.name(), request.description(), request.unit(),
                request.active(), request.type(), request.taxStatus(),
                request.category() != null ? request.category() : ServiceCategory.fromLegacyType(request.type()),
                request.taxRateIds());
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

        if (request.type() != FacilityType.TAX && request.taxStatus() != null) {
            throw new ValidationException(
                    "Лише послуга типу «Податок» може мати податковий статус"
            );
        }

        if (request.type() == FacilityType.TAX && request.category() != null) {
            throw new ValidationException("Податок не належить до категорії послуг");
        }
        if (request.type() == FacilityType.TAX && request.taxRateIds() != null && !request.taxRateIds().isEmpty()) {
            throw new ValidationException("До послуги типу «Податок» не можна прив'язувати інші податки");
        }
        if (request.type() != FacilityType.TAX && request.category() == null) {
            throw new ValidationException("Оберіть категорію послуги");
        }
        if (request.type() != FacilityType.STANDARD && request.type() != FacilityType.TAX
                && request.category() != ServiceCategory.fromLegacyType(request.type())) {
            throw new ValidationException("Категорія не відповідає призначенню послуги");
        }
        if (request.type() == FacilityType.TAX && request.taxStatus() != null
                && request.taxStatus() != TaxStatus.RESIDENT
                && request.taxStatus() != TaxStatus.NON_RESIDENT) {
            throw new ValidationException(
                    "Для туристичного збору необхідно вказати RESIDENT або NON_RESIDENT"
            );
        }
    }

    private Set<TaxRateEntity> resolveTaxRates(Long hotelId, Set<Long> taxRateIds) {
        if (taxRateIds == null || taxRateIds.isEmpty()) {
            return new HashSet<>();
        }
        List<TaxRateEntity> found = taxRateRepository.findAllByIdInAndHotelId(taxRateIds, hotelId);
        if (found.size() != taxRateIds.size()) {
            throw new ValidationException("Деякі обрані податкові ставки не знайдені або належать іншому готелю");
        }
        if (found.stream().anyMatch(r -> r.getTaxType() == com.sirius.sirius.store.enums.TaxType.TOURIST_TAX))
            throw new ValidationException("Туристичний збір налаштовується окремим правилом");
        return new HashSet<>(found);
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
