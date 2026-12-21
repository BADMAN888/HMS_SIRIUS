package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.TaxRateRequest;
import com.sirius.sirius.dto.TaxRateResponse;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.mappers.TaxRateMapper;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.TaxRateEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.enums.TaxBaseType;
import com.sirius.sirius.store.enums.TaxCalculationMethod;
import com.sirius.sirius.store.enums.TaxType;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.TaxRateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TaxRateService {

    private final TaxRateRepository taxRateRepository;
    private final HotelRepository hotelRepository;
    private final TaxRateMapper taxRateMapper;
    private final HotelAccessService hotelAccess;

    public List<TaxRateResponse> getByHotelId(Long hotelId) {
        requireHotelAccess(hotelId);
        if (!hotelRepository.existsById(hotelId)) {
            throw new NotFoundException("Готель з ID " + hotelId + " не знайдено");
        }
        return taxRateRepository.findAllByHotelIdOrderByIdAsc(hotelId)
                .stream()
                .map(taxRateMapper::toResponse)
                .toList();
    }

    public List<TaxRateResponse> getActiveByHotelId(Long hotelId) {
        requireHotelAccess(hotelId);
        if (!hotelRepository.existsById(hotelId)) {
            throw new NotFoundException("Готель з ID " + hotelId + " не знайдено");
        }
        return taxRateRepository.findAllByHotelIdAndActiveTrueOrderByIdAsc(hotelId)
                .stream()
                .map(taxRateMapper::toResponse)
                .toList();
    }

    @Transactional
    public TaxRateResponse create(TaxRateRequest request) {
        validateRequest(request);
        requireHotelAccess(request.hotelId());
        HotelEntity hotel = hotelRepository.findById(request.hotelId())
                .orElseThrow(() -> new NotFoundException("Готель з ID " + request.hotelId() + " не знайдено"));

        TaxRateEntity entity = taxRateMapper.toEntity(normalize(request));
        entity.setHotel(hotel);
        return taxRateMapper.toResponse(taxRateRepository.save(entity));
    }

    @Transactional
    public TaxRateResponse update(Long id, TaxRateRequest request) {
        TaxRateEntity entity = getTaxRate(id);
        validateRequest(request);
        if (!entity.getHotel().getId().equals(request.hotelId())) {
            throw new ValidationException("Не можна змінювати готель для існуючої податкової ставки");
        }
        taxRateMapper.updateEntity(normalize(request), entity);
        return taxRateMapper.toResponse(taxRateRepository.save(entity));
    }

    @Transactional
    public TaxRateResponse activate(Long id) {
        TaxRateEntity entity = getTaxRate(id);
        entity.setActive(true);
        return taxRateMapper.toResponse(taxRateRepository.save(entity));
    }

    @Transactional
    public TaxRateResponse deactivate(Long id) {
        TaxRateEntity entity = getTaxRate(id);
        entity.setActive(false);
        return taxRateMapper.toResponse(taxRateRepository.save(entity));
    }

    private TaxRateRequest normalize(TaxRateRequest request) {
        TaxBaseType baseType = request.baseType() != null
                ? request.baseType()
                : (request.taxType() == TaxType.EXCISE && request.calculationMethod() == TaxCalculationMethod.PERCENTAGE
                ? TaxBaseType.PRICE_WITH_VAT
                : TaxBaseType.NET_PRICE);
        return new TaxRateRequest(
                request.hotelId(),
                request.name().trim(),
                request.taxType(),
                request.calculationMethod(),
                baseType,
                request.rate(),
                request.inclusive(),
                request.active()
        );
    }

    private void validateRequest(TaxRateRequest request) {
        if (request == null || request.hotelId() == null || request.taxType() == null
                || request.calculationMethod() == null || request.rate() == null) {
            throw new ValidationException("Заповніть обов'язкові параметри податкової ставки");
        }
        if (request.rate().signum() < 0) {
            throw new ValidationException("Ставка податку не може бути від'ємною");
        }
        if (request.calculationMethod() == TaxCalculationMethod.PERCENTAGE
                && request.rate().compareTo(new BigDecimal("100")) > 0) {
            throw new ValidationException("Відсоткова ставка податку не може перевищувати 100%");
        }
        if (request.calculationMethod() == TaxCalculationMethod.FIXED_PER_UNIT
                && request.baseType() == TaxBaseType.PRICE_WITH_VAT) {
            throw new ValidationException("Фіксована ставка на одиницю не може використовувати базу PRICE_WITH_VAT");
        }
    }

    private TaxRateEntity getTaxRate(Long id) {
        TaxRateEntity entity = taxRateRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Податкову ставку з ID " + id + " не знайдено"));
        requireHotelAccess(entity.getHotel().getId());
        return entity;
    }

    private void requireHotelAccess(Long hotelId) {
        if (!hotelAccess.canAccessHotel(hotelId)) {
            throw new ForbiddenException("No access to hotel");
        }
    }
}
