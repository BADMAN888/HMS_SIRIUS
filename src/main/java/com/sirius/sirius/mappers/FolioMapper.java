
package com.sirius.sirius.mappers;

import com.sirius.sirius.dto.FolioResponse;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(
        componentModel = "spring",
        uses = {
                AccrualMapper.class,
                PaymentMapper.class,
                LegalEntityMapper.class
        }
)
public interface FolioMapper {

    @Mapping(target = "hotelId", source = "hotel.id")
    @Mapping(target = "reservationId", source = "reservation.id")
    @Mapping(target = "groupBookingId", source = "groupBooking.id")
    @Mapping(target = "groupBookingName", source = "groupBooking.groupName")
    @Mapping(target = "groupBookingReference", source = "groupBooking.reference")
    @Mapping(target = "recipientId", source = "recipient.id")
    @Mapping(target = "payerId", source = "payer.id")
    @Mapping(target = "serviceProviderId", source = "serviceProvider.id")
    @Mapping(target = "serviceProviderName", source = "serviceProvider.shortName")
    @Mapping(target = "balance", expression = "java(entity.getBalance())")
    FolioResponse toResponse(FolioEntity entity);
}
