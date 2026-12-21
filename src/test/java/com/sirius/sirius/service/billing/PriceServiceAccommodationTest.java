package com.sirius.sirius.service.billing;

import com.sirius.sirius.store.entity.billing.*;
import com.sirius.sirius.store.enums.ComponentPriceSource;
import com.sirius.sirius.store.enums.FacilityType;
import com.sirius.sirius.store.repository.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class PriceServiceAccommodationTest {

    @Test
    void usesAccommodationItemInsteadOfLegacyBasePrice() {
        var items = mock(PriceListItemRepository.class);
        var components = mock(ServiceComponentRepository.class);
        var service = new PriceService(null, null, null, null, null, items, components);
        var facility = FacilityEntity.builder().id(7L).type(FacilityType.ACCOMMODATION).build();
        var component = ServiceComponentEntity.builder().facility(facility)
                .priceSource(ComponentPriceSource.FACILITY_PRICE).build();
        var list = PriceListEntity.builder().id(8L).basePrice(new BigDecimal("999")).build();
        when(components.findAllByRateIdAndActiveTrueOrderBySortOrderAscIdAsc(1L)).thenReturn(List.of(component));
        when(items.findByPriceListIdAndFacilityId(8L, 7L))
                .thenReturn(Optional.of(PriceListItemEntity.builder().price(new BigDecimal("1200")).build()));

        assertThat(service.accommodationPrice(1L, list)).contains(new BigDecimal("1200"));
        when(items.findByPriceListIdAndFacilityId(8L, 7L)).thenReturn(Optional.empty());
        assertThat(service.accommodationPrice(1L, list)).isEmpty();
    }
}
