package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.TouristTaxRuleDtos.*;
import com.sirius.sirius.exception.*;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.*;
import com.sirius.sirius.store.entity.billing.TouristTaxRuleEntity.TouristQuantityBasis;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.*;
import com.sirius.sirius.store.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class TouristTaxRuleService {
    private final TouristTaxRuleRepository rules;
    private final TaxRateRepository rates;
    private final HotelRepository hotels;
    private final HotelAccessService access;
    private final Clock clock;

    public List<Response> list(Long hotelId) {
        requireHotel(hotelId);
        return rules.findAllByHotelIdOrderByValidFromDescIdDesc(hotelId).stream().map(this::response).toList();
    }
    @Transactional
    public Response save(Long hotelId, Long id, Request request) {
        requireHotel(hotelId);
        hotels.findByIdForUpdate(hotelId).orElseThrow(() -> new NotFoundException("Готель не знайдено"));
        var rate = rates.findById(request.taxRateId()).orElseThrow(() -> new NotFoundException("Ставку не знайдено"));
        if (!rate.getHotel().getId().equals(hotelId) || rate.getTaxType() != TaxType.TOURIST_TAX)
            throw new ValidationException("Оберіть ставку туристичного збору цього готелю");
        if (rate.getCalculationMethod() == TaxCalculationMethod.FIXED_PER_UNIT && rate.getRate().stripTrailingZeros().scale() > 2)
            throw new ValidationException("Фіксована ставка має містити не більше двох десяткових знаків");
        if (rate.getCalculationMethod() == TaxCalculationMethod.PERCENTAGE
                && (request.baseAmount() == null || request.baseAmount().signum() <= 0 || request.validTo() == null
                || request.validFrom().getYear() != request.validTo().getYear()))
            throw new ValidationException("Для відсоткової ставки вкажіть базу та період у межах одного року");
        if (request.taxStatus() == TaxStatus.EXEMPT || (request.validTo() != null && request.validTo().isBefore(request.validFrom())))
            throw new ValidationException("Некоректний статус або період");
        if (request.active()) for (var other : rules.findAllByHotelIdOrderByValidFromDescIdDesc(hotelId)) {
            if (other.isActive() && !Objects.equals(other.getId(), id) && other.getTaxStatus() == request.taxStatus()
                    && (request.validTo() == null || !other.getValidFrom().isAfter(request.validTo()))
                    && (other.getValidTo() == null || !other.getValidTo().isBefore(request.validFrom())))
                throw new ConflictException("Періоди активних правил для цього статусу перетинаються");
        }
        var rule = id == null ? new TouristTaxRuleEntity() : rules.findByIdAndHotelId(id, hotelId)
                .orElseThrow(() -> new NotFoundException("Правило не знайдено"));
        rule.setHotelId(hotelId); rule.setTaxRateId(rate.getId()); rule.setTaxStatus(request.taxStatus());
        rule.setQuantityBasis(request.quantityBasis()); rule.setValidFrom(request.validFrom());
        rule.setValidTo(request.validTo());
        rule.setBaseAmount(rate.getCalculationMethod() == TaxCalculationMethod.PERCENTAGE ? request.baseAmount() : null);
        rule.setActive(request.active());
        return response(rules.save(rule));
    }
    public List<AccrualEntity> calculate(ReservationEntity reservation, LocalDate start, List<AccrualEntity> components) {
        Long hotelId = reservation.getRoom().getHotel().getId();
        TaxStatus status = reservation.getTaxStatus();
        if (status == null || status == TaxStatus.EXEMPT) return List.of();
        var configured = rules.findAllByHotelIdOrderByValidFromDescIdDesc(hotelId).stream()
                .filter(r -> r.isActive() && r.getTaxStatus() == status).toList();
        if (configured.stream().noneMatch(r -> !r.getValidFrom().isAfter(reservation.getCheckOut().toLocalDate().minusDays(1))
                && (r.getValidTo() == null || !r.getValidTo().isBefore(start)))) return List.of();
        if (components.stream().anyMatch(a -> a.getFacility() != null && a.getFacility().isTouristTax()))
            throw new ConflictException("Приберіть стару складову туристичного збору з тарифу перед використанням нового правила");
        Map<Long, TaxRateEntity> loaded = new HashMap<>();
        var result = new ArrayList<AccrualEntity>();
        for (LocalDate date = start; date.isBefore(reservation.getCheckOut().toLocalDate()); date = date.plusDays(1)) {
            LocalDate day = date;
            var rule = configured.stream().filter(r -> !day.isBefore(r.getValidFrom())
                    && (r.getValidTo() == null || !day.isAfter(r.getValidTo()))).findFirst().orElse(null);
            if (rule == null) continue;
            var rate = loaded.computeIfAbsent(rule.getTaxRateId(), key -> rates.findById(key)
                    .orElseThrow(() -> new NotFoundException("Ставку туристичного збору не знайдено")));
            if (!rate.isActive() || rate.getTaxType() != TaxType.TOURIST_TAX)
                throw new ConflictException("Ставка туристичного збору неактивна або має некоректний тип");
            boolean percentage = rate.getCalculationMethod() == TaxCalculationMethod.PERCENTAGE;
            if (percentage && (rule.getBaseAmount() == null || rule.getValidTo() == null
                    || rule.getValidFrom().getYear() != rule.getValidTo().getYear()))
                throw new ConflictException("Для відсоткової ставки налаштуйте річну базу");
            if (!percentage && rate.getRate().stripTrailingZeros().scale() > 2)
                throw new ConflictException("Некоректна точність фіксованої ставки");
            int count = rule.getQuantityBasis() == TouristQuantityBasis.ADULTS ? reservation.getAdults()
                    : Math.addExact(reservation.getAdults(), reservation.getChildren());
            if (count == 0) continue;
            BigDecimal quantity = BigDecimal.valueOf(count);
            BigDecimal unit = percentage ? rule.getBaseAmount().multiply(rate.getRate())
                    .divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP) : rate.getRate();
            BigDecimal amount = unit.multiply(quantity).setScale(2, java.math.RoundingMode.HALF_UP);
            var a = AccrualEntity.builder().hotel(reservation.getRoom().getHotel()).reservation(reservation)
                    .source(AccrualSource.AUTOMATIC).name(rate.getName()).unitPrice(unit)
                    .quantity(quantity).amount(amount).netAmount(BigDecimal.ZERO).taxAmount(amount)
                    .serviceDate(date).accruedAt(LocalDateTime.now(clock)).build();
            a.getTaxes().add(AccrualTaxEntity.builder().accrual(a).taxRate(rate).taxName(rate.getName())
                    .taxType(TaxType.TOURIST_TAX).calculationMethod(rate.getCalculationMethod())
                    .rate(rate.getRate()).baseAmount(percentage ? rule.getBaseAmount().multiply(quantity) : amount)
                    .taxAmount(amount).inclusive(false).build());
            result.add(a);
        }
        return result;
    }
    private void requireHotel(Long id) {
        if (!access.canAccessHotel(id)) throw new ForbiddenException("No access to hotel");
    }
    private Response response(TouristTaxRuleEntity r) {
        return new Response(r.getId(), r.getHotelId(), r.getTaxRateId(), r.getTaxStatus(),
                r.getQuantityBasis(), r.getValidFrom(), r.getValidTo(), r.getBaseAmount(), r.isActive());
    }
}
