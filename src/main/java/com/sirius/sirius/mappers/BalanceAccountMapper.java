
package com.sirius.sirius.mappers;

import com.sirius.sirius.dto.BalanceAccountResponse;
import com.sirius.sirius.store.entity.billing.BalanceAccountEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface BalanceAccountMapper {

    @Mapping(target = "profileId", source = "customer.id")
    @Mapping(target = "hotelId", source = "hotel.id")
    BalanceAccountResponse toResponse(BalanceAccountEntity entity);
}
