package com.sirius.sirius.dto;
import com.sirius.sirius.store.enums.TaxStatus;
import com.sirius.sirius.store.entity.billing.TouristTaxRuleEntity.TouristQuantityBasis;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.math.BigDecimal;
public final class TouristTaxRuleDtos {
    private TouristTaxRuleDtos() {}
    public record Request(@NotNull @Positive Long taxRateId, @NotNull TaxStatus taxStatus,
                          @NotNull TouristQuantityBasis quantityBasis, @NotNull LocalDate validFrom,
                          LocalDate validTo, @DecimalMin("0.01") @Digits(integer=10, fraction=2) BigDecimal baseAmount, boolean active) {}
    public record Response(Long id, Long hotelId, Long taxRateId, TaxStatus taxStatus,
                           TouristQuantityBasis quantityBasis, LocalDate validFrom, LocalDate validTo, BigDecimal baseAmount, boolean active) {}
}
