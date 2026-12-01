package com.sirius.sirius.mappers;

import com.sirius.sirius.dto.ReservationCheckInResponse;
import com.sirius.sirius.dto.ReservationCheckOutResponse;
import com.sirius.sirius.dto.ReservationRequest;
import com.sirius.sirius.dto.ReservationResponse;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.reservation.ProfileEntity;
import com.sirius.sirius.store.entity.reservation.ReservationEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

@Mapper(
        componentModel = "spring",
        uses = {RoomMapper.class, CompanyMapper.class, ProfileMapper.class}
)
public interface ReservationMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "confirmationNumber", ignore = true)
    @Mapping(target = "room", ignore = true)
    @Mapping(target = "rate", ignore = true)
    @Mapping(target = "paymentCategory", ignore = true)
    @Mapping(target = "primaryGuest", ignore = true)
    @Mapping(target = "cancellationReason", ignore = true)
    @Mapping(target = "actualCheckIn", ignore = true)
    @Mapping(target = "guests", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "comments", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "folios", ignore = true)
    @Mapping(target = "sourceCompany", ignore = true)
    @Mapping(target = "operatorCompany", ignore = true)
    @Mapping(target = "groupBooking", ignore = true)
    @Mapping(target = "taxStatus", source = "taxStatus")
    ReservationEntity toEntity(ReservationRequest request);

    @Mapping(
            target = "guestIds",
            expression = "java(entity.getGuests().stream().map(com.sirius.sirius.store.entity.reservation.ProfileEntity::getId).collect(java.util.stream.Collectors.toSet()))"
    )
    @Mapping(
            target = "folioId",
            expression = "java(getFirstFolioId(entity.getFolios()))"
    )
    @Mapping(target = "paymentCategoryId", source = "paymentCategory.id")
    @Mapping(target = "paymentCategoryName", source = "paymentCategory.name")
    @Mapping(target = "taxStatus", source = "taxStatus")
    ReservationResponse toResponse(ReservationEntity entity);

    @Mapping(target = "roomId", source = "room.id")
    @Mapping(target = "guestFirstName", expression = "java(getFirstName(entity.getGuests()))")
    @Mapping(target = "guestLastName", expression = "java(getLastName(entity.getGuests()))")
    @Mapping(target = "guestMiddleName", expression = "java(getMiddleName(entity.getGuests()))")
    @Mapping(
            target = "totalAmount",
            expression = "java(getTotalAmount(entity.getFolios()))"
    )
    ReservationCheckInResponse toCheckInResponse(ReservationEntity entity);

    @Mapping(target = "roomId", source = "room.id")
    @Mapping(target = "guestFirstName", expression = "java(getFirstName(entity.getGuests()))")
    @Mapping(target = "guestLastName", expression = "java(getLastName(entity.getGuests()))")
    @Mapping(target = "guestMiddleName", expression = "java(getMiddleName(entity.getGuests()))")
    @Mapping(
            target = "totalAmount",
            expression = "java(getTotalAmount(entity.getFolios()))"
    )
    ReservationCheckOutResponse toCheckOutResponse(ReservationEntity entity);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "confirmationNumber", ignore = true)
    @Mapping(target = "room", ignore = true)
    @Mapping(target = "rate", ignore = true)
    @Mapping(target = "paymentCategory", ignore = true)
    @Mapping(target = "primaryGuest", ignore = true)
    @Mapping(target = "cancellationReason", ignore = true)
    @Mapping(target = "actualCheckIn", ignore = true)
    @Mapping(target = "guests", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "comments", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "folios", ignore = true)
    @Mapping(target = "sourceCompany", ignore = true)
    @Mapping(target = "operatorCompany", ignore = true)
    @Mapping(target = "groupBooking", ignore = true)
    @Mapping(target = "taxStatus", source = "taxStatus")
    void updateEntity(
            ReservationRequest request,
            @MappingTarget ReservationEntity entity
    );

    default Long getFirstFolioId(List<FolioEntity> folios) {
        if (folios == null || folios.isEmpty()) {
            return null;
        }

        return folios.get(0).getId();
    }

    default BigDecimal getTotalAmount(List<FolioEntity> folios) {
        if (folios == null || folios.isEmpty()) {
            return BigDecimal.ZERO;
        }

        return folios.stream()
                .map(FolioEntity::getTotalAmount)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    default ProfileEntity getPrimaryGuest(Set<ProfileEntity> guests) {
        if (guests == null || guests.isEmpty()) {
            return null;
        }

        return guests.iterator().next();
    }

    default String getFirstName(Set<ProfileEntity> guests) {
        ProfileEntity guest = getPrimaryGuest(guests);
        return guest != null ? guest.getFirstName() : null;
    }

    default String getLastName(Set<ProfileEntity> guests) {
        ProfileEntity guest = getPrimaryGuest(guests);
        return guest != null ? guest.getLastName() : null;
    }

    default String getMiddleName(Set<ProfileEntity> guests) {
        ProfileEntity guest = getPrimaryGuest(guests);
        return guest != null ? guest.getMiddleName() : null;
    }
}
