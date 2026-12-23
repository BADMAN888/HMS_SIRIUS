package com.sirius.sirius.mappers;

import com.sirius.sirius.dto.LegalEntityRequest;
import com.sirius.sirius.dto.LegalEntityResponse;
import com.sirius.sirius.store.entity.billing.LegalEntityEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface LegalEntityMapper {
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "active", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "hotels", ignore = true)
    @Mapping(target = "vatPayer", expression = "java(request.vatPayer() == null ? true : request.vatPayer())")
    @Mapping(target = "excisePayer", expression = "java(request.excisePayer() == null ? true : request.excisePayer())")
    LegalEntityEntity toEntity(LegalEntityRequest request);

    LegalEntityResponse toResponse(LegalEntityEntity entity);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "active", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "hotels", ignore = true)
    @Mapping(target = "vatPayer", expression = "java(request.vatPayer() == null ? entity.isVatPayer() : request.vatPayer())")
    @Mapping(target = "excisePayer", expression = "java(request.excisePayer() == null ? entity.isExcisePayer() : request.excisePayer())")
    @Mapping(target = "address", expression = "java(request.address() == null ? entity.getAddress() : request.address())")
    @Mapping(target = "country", expression = "java(request.address() == null ? entity.getCountry() : request.country())")
    void updateEntity(LegalEntityRequest request, @MappingTarget LegalEntityEntity entity);
}
