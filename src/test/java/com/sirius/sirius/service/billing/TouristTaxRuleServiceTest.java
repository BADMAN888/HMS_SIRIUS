package com.sirius.sirius.service.billing;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.*;
import com.sirius.sirius.store.entity.billing.TouristTaxRuleEntity.TouristQuantityBasis;
import com.sirius.sirius.store.entity.hotel.*;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import com.sirius.sirius.store.enums.*;
import com.sirius.sirius.store.repository.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TouristTaxRuleServiceTest {
    final TouristTaxRuleRepository rules=mock(TouristTaxRuleRepository.class);
    final TaxRateRepository rates=mock(TaxRateRepository.class);
    final TouristTaxRuleService service=new TouristTaxRuleService(rules,rates,mock(HotelRepository.class),
            mock(HotelAccessService.class),Clock.fixed(Instant.parse("2026-12-09T12:00:00Z"),ZoneOffset.UTC));
    @Test void chargesOnlyConfiguredNightsAndAdults() {
        var hotel=new HotelEntity();hotel.setId(1L);
        var room=new RoomEntity();room.setHotel(hotel);
        var reservation=new ReservationEntity();reservation.setRoom(room);reservation.setAdults(2);reservation.setChildren(1);
        reservation.setTaxStatus(TaxStatus.RESIDENT);
        reservation.setCheckIn(LocalDate.of(2026,12,9).atStartOfDay());
        reservation.setCheckOut(LocalDate.of(2026,12,12).atStartOfDay());
        var rule=new TouristTaxRuleEntity();rule.setActive(true);rule.setTaxStatus(TaxStatus.RESIDENT);
        rule.setQuantityBasis(TouristQuantityBasis.ADULTS);rule.setTaxRateId(5L);
        rule.setValidFrom(LocalDate.of(2026,12,10));rule.setValidTo(LocalDate.of(2026,12,10));
        var rate=TaxRateEntity.builder().id(5L).name("Tourist tax").rate(new BigDecimal("12.50"))
                .taxType(TaxType.TOURIST_TAX).calculationMethod(TaxCalculationMethod.FIXED_PER_UNIT).active(true).build();
        when(rules.findAllByHotelIdOrderByValidFromDescIdDesc(1L)).thenReturn(List.of(rule));
        when(rates.findById(5L)).thenReturn(Optional.of(rate));
        var result=service.calculate(reservation,LocalDate.of(2026,12,9),List.of());
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getServiceDate()).isEqualTo(LocalDate.of(2026,12,10));
        assertThat(result.getFirst().getAmount()).isEqualByComparingTo("25.00");
        assertThat(result.getFirst().getTaxes().getFirst().getTaxType()).isEqualTo(TaxType.TOURIST_TAX);
    }
    @Test void calculatesPercentageFromConfiguredAnnualBase() {
        var hotel=new HotelEntity();hotel.setId(1L);
        var room=new RoomEntity();room.setHotel(hotel);
        var reservation=new ReservationEntity();reservation.setRoom(room);reservation.setAdults(2);reservation.setChildren(0);
        reservation.setTaxStatus(TaxStatus.NON_RESIDENT);
        reservation.setCheckOut(LocalDate.of(2026,12,10).atStartOfDay());
        var rule=new TouristTaxRuleEntity();rule.setActive(true);rule.setTaxStatus(TaxStatus.NON_RESIDENT);
        rule.setQuantityBasis(TouristQuantityBasis.GUESTS);rule.setTaxRateId(5L);
        rule.setValidFrom(LocalDate.of(2026,1,1));rule.setValidTo(LocalDate.of(2026,12,31));
        rule.setBaseAmount(new BigDecimal("8000"));
        var rate=TaxRateEntity.builder().id(5L).name("Tourist tax").rate(new BigDecimal("0.5"))
                .taxType(TaxType.TOURIST_TAX).calculationMethod(TaxCalculationMethod.PERCENTAGE).active(true).build();
        when(rules.findAllByHotelIdOrderByValidFromDescIdDesc(1L)).thenReturn(List.of(rule));
        when(rates.findById(5L)).thenReturn(Optional.of(rate));
        var result=service.calculate(reservation,LocalDate.of(2026,12,9),List.of());
        assertThat(result.getFirst().getAmount()).isEqualByComparingTo("80.00");
        assertThat(result.getFirst().getTaxes().getFirst().getBaseAmount()).isEqualByComparingTo("16000");
    }
}
