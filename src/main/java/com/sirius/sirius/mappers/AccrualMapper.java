package com.sirius.sirius.mappers;

import com.sirius.sirius.dto.AccrualResponse;
import com.sirius.sirius.dto.AccrualTaxResponse;
import com.sirius.sirius.store.entity.billing.AccrualEntity;
import com.sirius.sirius.store.entity.billing.AccrualTaxEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface AccrualMapper {

    @Mapping(target = "hotelId", source = "hotel.id")
    @Mapping(target = "reservationId", source = "reservation.id")
    @Mapping(target = "recipientId", source = "recipient.id")
    @Mapping(target = "folioId", source = "folio.id")
    @Mapping(target = "facilityId", source = "facility.id")
    @Mapping(target = "serviceComponentId", source = "serviceComponent.id")
    @Mapping(target = "sourceRateComponentId", source = "sourceRateComponent.id")
    AccrualResponse toResponse(AccrualEntity entity);

    @Mapping(target = "taxRateId", source = "taxRate.id")
    AccrualTaxResponse toTaxResponse(AccrualTaxEntity entity);
}
