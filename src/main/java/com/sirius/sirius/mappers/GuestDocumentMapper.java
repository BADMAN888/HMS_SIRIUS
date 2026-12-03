
package com.sirius.sirius.mappers;

import com.sirius.sirius.dto.GuestDocumentRequest;
import com.sirius.sirius.dto.GuestDocumentResponse;
import com.sirius.sirius.store.entity.reservation.GuestDocumentEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.Named;

@Mapper(componentModel = "spring")
public interface GuestDocumentMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "profile", ignore = true)
    @Mapping(target = "hotel", ignore = true)
    @Mapping(target = "documentNumberHash", ignore = true)
    GuestDocumentEntity toEntity(GuestDocumentRequest request);

    @Mapping(target = "documentNumber", expression = "java(mask(entity.getDocumentNumber()))")
    @Mapping(target = "recordNumber", expression = "java(mask(entity.getRecordNumber()))")
    GuestDocumentResponse toResponse(GuestDocumentEntity entity);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "profile", ignore = true)
    @Mapping(target = "hotel", ignore = true)
    @Mapping(target = "documentNumberHash", ignore = true)
    void updateEntity(
            GuestDocumentRequest request,
            @MappingTarget GuestDocumentEntity entity
    );

    @Named("maskGuestDocumentValue")
    default String mask(String value) {
        if (value == null || value.isBlank()) return value;
        String trimmed = value.trim();
        int visible = Math.min(4, trimmed.length());
        return "*".repeat(Math.max(0, trimmed.length() - visible)) + trimmed.substring(trimmed.length() - visible);
    }
}
