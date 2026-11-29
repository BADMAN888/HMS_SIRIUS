package com.sirius.sirius.security;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class DocumentNumberAttributeConverterTest {
    private static final String AES_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String HASH_KEY = "YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU2Nzg=";

    private final DocumentNumberCrypto crypto = new DocumentNumberCrypto("test-v1", AES_KEY, "", HASH_KEY);
    private final DocumentNumberAttributeConverter converter =
            new DocumentNumberAttributeConverter(crypto);

    @Test
    void converterEncryptsWithKeyIdAndRoundTrips() {
        String encrypted = converter.convertToDatabaseColumn("AB 123-456");

        assertTrue(encrypted.startsWith("test-v1:"));
        assertNotEquals("AB 123-456", encrypted);
        assertEquals("AB 123-456", converter.convertToEntityAttribute(encrypted));
        assertNotEquals(encrypted, converter.convertToDatabaseColumn("AB 123-456"));
    }

    @Test
    void tamperedCiphertextIsRejected() {
        String encrypted = crypto.encrypt("document-secret");
        int separator = encrypted.indexOf(':');
        byte[] payload = Base64.getDecoder().decode(encrypted.substring(separator + 1));
        payload[payload.length - 1] ^= 1;
        String tampered = encrypted.substring(0, separator + 1)
                + Base64.getEncoder().encodeToString(payload);

        assertThrows(IllegalArgumentException.class, () -> converter.convertToEntityAttribute(tampered));
    }

    @Test
    void documentLookupHashUsesSeparateNormalizedHmacKey() {
        assertEquals(crypto.hash(" ab-123 456 "), crypto.hash("AB123456"));
        assertEquals(64, crypto.hash("AB123456").length());
        assertNotEquals(crypto.hash("AB123456"), crypto.hash("AB123457"));
    }

    @Test
    void keyIdAllowsDecryptingOldCiphertextAfterRotation() {
        String oldKey = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
        String newKey = "ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA=";
        DocumentNumberCrypto oldCrypto = new DocumentNumberCrypto("old", oldKey, "", HASH_KEY);
        DocumentNumberCrypto rotatedCrypto = new DocumentNumberCrypto(
                "new", newKey, "old=" + oldKey, HASH_KEY);
        String oldValue = oldCrypto.encrypt("passport-secret");

        assertTrue(oldValue.startsWith("old:"));
        assertEquals("passport-secret", rotatedCrypto.decrypt(oldValue));
        assertTrue(rotatedCrypto.encrypt("passport-secret").startsWith("new:"));
    }
}
