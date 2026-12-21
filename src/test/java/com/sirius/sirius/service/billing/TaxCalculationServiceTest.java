package com.sirius.sirius.service.billing;

import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.FacilityEntity;
import com.sirius.sirius.store.entity.billing.LegalEntityEntity;
import com.sirius.sirius.store.entity.billing.TaxRateEntity;
import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.enums.TaxBaseType;
import com.sirius.sirius.store.enums.TaxCalculationMethod;
import com.sirius.sirius.store.enums.TaxType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TaxCalculationServiceTest {

    private final TaxCalculationService service = new TaxCalculationService();

    @Test
    void calculatesInclusiveVat7ForAccommodation() {
        TaxRateEntity vat7 = TaxRateEntity.builder()
                .id(1L).name("ПДВ 7%").taxType(TaxType.VAT)
                .calculationMethod(TaxCalculationMethod.PERCENTAGE)
                .baseType(TaxBaseType.NET_PRICE)
                .rate(new BigDecimal("7.00")).inclusive(true).active(true).build();

        var result = service.calculate(new BigDecimal("1070.00"), new BigDecimal("2.000"), List.of(vat7), null);

        assertThat(result.grossAmount()).isEqualByComparingTo("2140.00");
        assertThat(result.taxAmount()).isEqualByComparingTo("140.00");
        assertThat(result.netAmount()).isEqualByComparingTo("2000.00");
        assertThat(result.breakdowns()).hasSize(1);
    }

    @Test
    void calculatesInclusiveVat20AndRetailExcise5() {
        TaxRateEntity vat20 = TaxRateEntity.builder()
                .id(1L).name("ПДВ 20%").taxType(TaxType.VAT)
                .calculationMethod(TaxCalculationMethod.PERCENTAGE)
                .baseType(TaxBaseType.NET_PRICE)
                .rate(new BigDecimal("20.00")).inclusive(true).active(true).build();
        TaxRateEntity excise5 = TaxRateEntity.builder()
                .id(2L).name("Акциз 5%").taxType(TaxType.EXCISE)
                .calculationMethod(TaxCalculationMethod.PERCENTAGE)
                .baseType(TaxBaseType.PRICE_WITH_VAT)
                .rate(new BigDecimal("5.00")).inclusive(true).active(true).build();

        var result = service.calculate(new BigDecimal("200.00"), BigDecimal.ONE, List.of(vat20, excise5), null);

        assertThat(result.grossAmount()).isEqualByComparingTo("200.00");
        // excise = 200 * 5 / 105 = 9.52; remaining = 190.48; vat = 190.48 * 20 / 120 = 31.75
        assertThat(result.taxAmount()).isEqualByComparingTo("41.27");
        assertThat(result.netAmount()).isEqualByComparingTo("158.73");
        assertThat(result.netAmount().add(result.taxAmount())).isEqualByComparingTo(result.grossAmount());
    }

    @Test
    void calculatesFixedPerUnitExciseAndVat() {
        TaxRateEntity vat20 = TaxRateEntity.builder()
                .id(1L).name("ПДВ 20%").taxType(TaxType.VAT)
                .calculationMethod(TaxCalculationMethod.PERCENTAGE)
                .baseType(TaxBaseType.NET_PRICE)
                .rate(new BigDecimal("20.00")).inclusive(true).active(true).build();
        TaxRateEntity fixedExcise = TaxRateEntity.builder()
                .id(2L).name("Акциз фіксований").taxType(TaxType.EXCISE)
                .calculationMethod(TaxCalculationMethod.FIXED_PER_UNIT)
                .baseType(TaxBaseType.NET_PRICE)
                .rate(new BigDecimal("10.00")).inclusive(true).active(true).build();

        var result = service.calculate(new BigDecimal("130.00"), new BigDecimal("2.000"), List.of(vat20, fixedExcise), null);

        // gross = 260; fixed excise = 20; remaining = 240; vat = 40; net = 200
        assertThat(result.grossAmount()).isEqualByComparingTo("260.00");
        assertThat(result.taxAmount()).isEqualByComparingTo("60.00");
        assertThat(result.netAmount()).isEqualByComparingTo("200.00");
    }

    @Test
    void skipsVatWhenLegalEntityIsNotVatPayer() {
        TaxRateEntity vat20 = TaxRateEntity.builder()
                .id(1L).name("ПДВ 20%").taxType(TaxType.VAT)
                .calculationMethod(TaxCalculationMethod.PERCENTAGE)
                .baseType(TaxBaseType.NET_PRICE)
                .rate(new BigDecimal("20.00")).inclusive(true).active(true).build();
        LegalEntityEntity fop = new LegalEntityEntity();
        fop.setVatPayer(false);
        fop.setExcisePayer(false);

        var result = service.calculate(new BigDecimal("120.00"), BigDecimal.ONE, List.of(vat20), fop);

        assertThat(result.grossAmount()).isEqualByComparingTo("120.00");
        assertThat(result.taxAmount()).isEqualByComparingTo("0.00");
        assertThat(result.netAmount()).isEqualByComparingTo("120.00");
        assertThat(result.breakdowns()).isEmpty();
    }

    @Test
    void doesNotApplyTaxesToTaxFacility() {
        TaxRateEntity vat20 = TaxRateEntity.builder()
                .id(1L).name("ПДВ 20%").taxType(TaxType.VAT)
                .calculationMethod(TaxCalculationMethod.PERCENTAGE)
                .baseType(TaxBaseType.NET_PRICE)
                .rate(new BigDecimal("20.00")).inclusive(true).active(true).build();
        FacilityEntity touristTax = FacilityEntity.builder()
                .id(10L).type(FacilityType.TAX).taxRates(Set.of(vat20)).build();
        AccrualEntity accrual = AccrualEntity.builder()
                .unitPrice(new BigDecimal("50.00")).quantity(BigDecimal.ONE).amount(new BigDecimal("50.00")).build();

        service.applyTaxes(accrual, touristTax, null);

        assertThat(accrual.getTaxAmount()).isEqualByComparingTo("0.00");
        assertThat(accrual.getNetAmount()).isEqualByComparingTo("50.00");
        assertThat(accrual.getTaxes()).isEmpty();
    }
}
