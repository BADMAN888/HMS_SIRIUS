package com.sirius.sirius.service.billing;

import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.AccrualTaxEntity;
import com.sirius.sirius.store.entity.billing.FacilityEntity;
import com.sirius.sirius.store.entity.billing.LegalEntityEntity;
import com.sirius.sirius.store.entity.billing.TaxRateEntity;
import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.enums.TaxBaseType;
import com.sirius.sirius.store.enums.TaxCalculationMethod;
import com.sirius.sirius.store.enums.TaxType;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Service
public class TaxCalculationService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    public void applyTaxes(AccrualEntity accrual, FacilityEntity facility, LegalEntityEntity serviceProvider) {
        if (accrual == null) return;
        BigDecimal unitPrice = accrual.getUnitPrice() == null ? BigDecimal.ZERO : accrual.getUnitPrice();
        BigDecimal quantity = accrual.getQuantity() == null ? BigDecimal.ZERO : accrual.getQuantity();

        Collection<TaxRateEntity> rates = (facility != null && facility.getType() != FacilityType.TAX)
                ? facility.getTaxRates()
                : List.of();

        TaxCalculationResult result = calculate(unitPrice, quantity, rates, serviceProvider);
        accrual.setAmount(result.grossAmount());
        accrual.setNetAmount(result.netAmount());
        accrual.setTaxAmount(result.taxAmount());

        if (accrual.getTaxes() == null) {
            accrual.setTaxes(new ArrayList<>());
        } else {
            accrual.getTaxes().clear();
        }
        for (TaxBreakdown item : result.breakdowns()) {
            accrual.getTaxes().add(AccrualTaxEntity.builder()
                    .accrual(accrual)
                    .taxRate(item.taxRate())
                    .taxName(item.taxRate().getName())
                    .taxType(item.taxRate().getTaxType())
                    .calculationMethod(item.taxRate().getCalculationMethod())
                    .rate(item.taxRate().getRate())
                    .baseAmount(item.baseAmount())
                    .taxAmount(item.taxAmount())
                    .inclusive(item.taxRate().isInclusive())
                    .build());
        }
    }

    public TaxCalculationResult calculate(
            BigDecimal unitPrice,
            BigDecimal quantity,
            Collection<TaxRateEntity> facilityTaxRates,
            LegalEntityEntity serviceProvider
    ) {
        BigDecimal grossAmount = unitPrice.multiply(quantity).setScale(2, RoundingMode.HALF_UP);
        if (grossAmount.signum() <= 0 || facilityTaxRates == null || facilityTaxRates.isEmpty()) {
            return new TaxCalculationResult(grossAmount, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), grossAmount, List.of());
        }

        List<TaxRateEntity> applicable = facilityTaxRates.stream()
                .filter(TaxRateEntity::isActive)
                .filter(rate -> isApplicableForLegalEntity(rate, serviceProvider))
                .toList();

        if (applicable.isEmpty()) {
            return new TaxCalculationResult(grossAmount, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), grossAmount, List.of());
        }

        List<TaxRateEntity> firstPassExcise = new ArrayList<>();
        List<TaxRateEntity> secondPassTaxes = new ArrayList<>();
        for (TaxRateEntity rate : applicable) {
            if (rate.getTaxType() == TaxType.EXCISE || rate.getBaseType() == TaxBaseType.PRICE_WITH_VAT) {
                firstPassExcise.add(rate);
            } else {
                secondPassTaxes.add(rate);
            }
        }

        List<TaxBreakdown> breakdowns = new ArrayList<>();
        BigDecimal remaining = grossAmount;

        // 1. Excise (fixed per unit first, then percentage on VAT-inclusive price)
        for (TaxRateEntity tax : firstPassExcise) {
            if (tax.getCalculationMethod() == TaxCalculationMethod.FIXED_PER_UNIT) {
                BigDecimal amt = tax.getRate().multiply(quantity).setScale(2, RoundingMode.HALF_UP);
                if (amt.compareTo(remaining) > 0) amt = remaining;
                remaining = remaining.subtract(amt);
                breakdowns.add(new TaxBreakdown(tax, remaining, amt));
            }
        }
        BigDecimal firstPassPercentSum = firstPassExcise.stream()
                .filter(t -> t.getCalculationMethod() == TaxCalculationMethod.PERCENTAGE)
                .map(TaxRateEntity::getRate)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (firstPassPercentSum.signum() > 0 && remaining.signum() > 0) {
            BigDecimal divisor = HUNDRED.add(firstPassPercentSum);
            BigDecimal baseForFirstPass = remaining;
            BigDecimal totalFirstPassPct = BigDecimal.ZERO;
            List<TaxBreakdown> temp = new ArrayList<>();
            for (TaxRateEntity tax : firstPassExcise) {
                if (tax.getCalculationMethod() != TaxCalculationMethod.PERCENTAGE) continue;
                BigDecimal amt = baseForFirstPass.multiply(tax.getRate()).divide(divisor, 2, RoundingMode.HALF_UP);
                totalFirstPassPct = totalFirstPassPct.add(amt);
                temp.add(new TaxBreakdown(tax, baseForFirstPass.subtract(amt), amt));
            }
            if (totalFirstPassPct.compareTo(remaining) > 0) {
                totalFirstPassPct = remaining;
            }
            remaining = remaining.subtract(totalFirstPassPct);
            breakdowns.addAll(temp);
        }

        // 2. VAT and other NET_PRICE taxes (inclusive in remaining gross)
        for (TaxRateEntity tax : secondPassTaxes) {
            if (tax.getCalculationMethod() == TaxCalculationMethod.FIXED_PER_UNIT) {
                BigDecimal amt = tax.getRate().multiply(quantity).setScale(2, RoundingMode.HALF_UP);
                if (amt.compareTo(remaining) > 0) amt = remaining;
                remaining = remaining.subtract(amt);
                breakdowns.add(new TaxBreakdown(tax, remaining, amt));
            }
        }
        BigDecimal secondPassPercentSum = secondPassTaxes.stream()
                .filter(t -> t.getCalculationMethod() == TaxCalculationMethod.PERCENTAGE)
                .map(TaxRateEntity::getRate)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (secondPassPercentSum.signum() > 0 && remaining.signum() > 0) {
            BigDecimal divisor = HUNDRED.add(secondPassPercentSum);
            BigDecimal baseAfterSecondPass = remaining.multiply(HUNDRED).divide(divisor, 2, RoundingMode.HALF_UP);
            for (TaxRateEntity tax : secondPassTaxes) {
                if (tax.getCalculationMethod() != TaxCalculationMethod.PERCENTAGE) continue;
                BigDecimal amt = remaining.multiply(tax.getRate()).divide(divisor, 2, RoundingMode.HALF_UP);
                breakdowns.add(new TaxBreakdown(tax, baseAfterSecondPass, amt));
            }
        }

        BigDecimal totalTax = breakdowns.stream()
                .map(TaxBreakdown::taxAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        if (totalTax.compareTo(grossAmount) > 0) {
            totalTax = grossAmount;
        }
        BigDecimal netAmount = grossAmount.subtract(totalTax).setScale(2, RoundingMode.HALF_UP);

        return new TaxCalculationResult(netAmount, totalTax, grossAmount, breakdowns);
    }

    private boolean isApplicableForLegalEntity(TaxRateEntity rate, LegalEntityEntity serviceProvider) {
        if (serviceProvider == null) return true;
        if (rate.getTaxType() == TaxType.VAT && !serviceProvider.isVatPayer()) return false;
        if (rate.getTaxType() == TaxType.EXCISE && !serviceProvider.isExcisePayer()) return false;
        return true;
    }

    public record TaxBreakdown(TaxRateEntity taxRate, BigDecimal baseAmount, BigDecimal taxAmount) {}

    public record TaxCalculationResult(
            BigDecimal netAmount,
            BigDecimal taxAmount,
            BigDecimal grossAmount,
            List<TaxBreakdown> breakdowns
    ) {}
}
