package com.sirius.sirius.mappers;

import com.sirius.sirius.store.entity.reservation.GuestDocumentEntity;
import com.sirius.sirius.store.enums.DocumentType;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class GuestDocumentMapperTest {
    private final GuestDocumentMapper mapper = Mappers.getMapper(GuestDocumentMapper.class);

    @Test
    void responseMasksDocumentAndRecordNumbers() {
        GuestDocumentEntity entity = new GuestDocumentEntity();
        entity.setId(1L);
        entity.setDocumentType(DocumentType.PASSPORT);
        entity.setDocumentNumber("passport-secret");
        entity.setRecordNumber("record-secret");

        var response = mapper.toResponse(entity);

        assertEquals("***********cret", response.documentNumber());
        assertEquals("*********cret", response.recordNumber());
        assertNotEquals(entity.getDocumentNumber(), response.documentNumber());
        assertNotEquals(entity.getRecordNumber(), response.recordNumber());
    }
}
