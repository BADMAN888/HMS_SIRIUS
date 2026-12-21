package com.sirius.sirius.mappers;

import com.sirius.sirius.dto.TaxRateRequest;
import com.sirius.sirius.dto.TaxRateResponse;
import com.sirius.sirius.store.entity.billing.TaxRateEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface TaxRateMapper {

    @Mapping(target = "hotelId", source = "hotel.id")
    TaxRateResponse toResponse(TaxRateEntity entity);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "hotel", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    TaxRateEntity toEntity(TaxRateRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "hotel", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateEntity(TaxRateRequest request, @MappingTarget TaxRateEntity entity);
}
