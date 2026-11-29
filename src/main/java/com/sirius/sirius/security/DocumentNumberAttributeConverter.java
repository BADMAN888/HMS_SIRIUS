package com.sirius.sirius.security;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.stereotype.Component;

@Component
@Converter
public class DocumentNumberAttributeConverter implements AttributeConverter<String, String> {
    private final DocumentNumberCrypto crypto;

    public DocumentNumberAttributeConverter(DocumentNumberCrypto crypto) {
        this.crypto = crypto;
    }

    @Override
    public String convertToDatabaseColumn(String attribute) {
        return crypto.encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        return crypto.decrypt(dbData);
    }
}
