
package com.sirius.sirius.mappers;

import com.sirius.sirius.dto.GuestDocumentRequest;
import com.sirius.sirius.dto.GuestDocumentResponse;
import com.sirius.sirius.store.entity.reservation.GuestDocumentEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface GuestDocumentMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "profile", ignore = true)
    @Mapping(target = "hotel", ignore = true)
    @Mapping(target = "documentNumberHash", ignore = true)
    GuestDocumentEntity toEntity(GuestDocumentRequest request);

    @Mapping(target = "documentNumber", expression = "java(maskSensitiveNumber(entity.getDocumentNumber()))")
    @Mapping(target = "recordNumber", expression = "java(maskSensitiveNumber(entity.getRecordNumber()))")
    GuestDocumentResponse toResponse(GuestDocumentEntity entity);

    default String maskSensitiveNumber(String value) {
        return value == null ? null : "••••";
    }

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "profile", ignore = true)
    @Mapping(target = "hotel", ignore = true)
    @Mapping(target = "documentNumberHash", ignore = true)
    void updateEntity(
            GuestDocumentRequest request,
            @MappingTarget GuestDocumentEntity entity
    );
}
