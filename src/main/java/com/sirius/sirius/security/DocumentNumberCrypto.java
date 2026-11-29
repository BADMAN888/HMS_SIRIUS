package com.sirius.sirius.security;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Component
public final class DocumentNumberCrypto {
    private static final int AES_KEY_BYTES = 32;
    private static final int HMAC_KEY_MIN_BYTES = 32;
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final String AES_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final SecureRandom secureRandom = new SecureRandom();
    private final String activeKeyId;
    private final byte[] activeKey;
    private final byte[] hashKey;
    private final Map<String, byte[]> decryptionKeys;

    public DocumentNumberCrypto(
            @Value("${app.data-encryption.key-id:v1}") String activeKeyId,
            @Value("${app.data-encryption.key-base64:}") String activeKeyBase64,
            @Value("${app.data-encryption.previous-keys:}") String previousKeys,
            @Value("${app.data-encryption.hash-key-base64:}") String hashKeyBase64
    ) {
        this.activeKeyId = normalizeKeyId(activeKeyId);
        this.activeKey = decodeKey(activeKeyBase64, AES_KEY_BYTES, "APP_DATA_ENCRYPTION_KEY_BASE64");
        this.hashKey = decodeKey(hashKeyBase64, HMAC_KEY_MIN_BYTES, "APP_DATA_ENCRYPTION_HASH_KEY_BASE64");
        this.decryptionKeys = new HashMap<>();
        if (activeKey != null) {
            decryptionKeys.put(this.activeKeyId, activeKey);
        }
        addPreviousKeys(previousKeys);
        if (hashKey != null && decryptionKeys.values().stream()
                .anyMatch(encryptionKey -> java.util.Arrays.equals(encryptionKey, hashKey))) {
            throw new IllegalArgumentException("Encryption and HMAC keys must be different");
        }
    }

    public String encrypt(String plaintext) {
        if (plaintext == null) return null;
        requireActiveEncryptionKey();
        byte[] iv = new byte[GCM_IV_BYTES];
        secureRandom.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(AES_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(activeKey, "AES"),
                    new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] payload = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(encrypted, 0, payload, iv.length, encrypted.length);
            return activeKeyId + ":" + Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not encrypt guest document data", exception);
        }
    }

    public String decrypt(String encoded) {
        if (encoded == null) return null;
        int separator = encoded.indexOf(':');
        if (separator < 1) {
            throw new IllegalArgumentException("Encrypted guest document data is invalid");
        }
        String keyId = encoded.substring(0, separator);
        byte[] key = decryptionKeys.get(keyId);
        if (key == null) {
            throw new IllegalStateException("No decryption key is configured for guest document key id " + keyId);
        }
        try {
            byte[] payload = Base64.getDecoder().decode(encoded.substring(separator + 1));
            if (payload.length <= GCM_IV_BYTES) {
                throw new IllegalArgumentException("Encrypted guest document data is invalid");
            }
            byte[] iv = java.util.Arrays.copyOfRange(payload, 0, GCM_IV_BYTES);
            byte[] ciphertext = java.util.Arrays.copyOfRange(payload, GCM_IV_BYTES, payload.length);
            Cipher cipher = Cipher.getInstance(AES_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(ciphertext), java.nio.charset.StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalArgumentException("Encrypted guest document data failed authentication", exception);
        }
    }

    public String hash(String documentNumber) {
        if (documentNumber == null) return null;
        if (hashKey == null) {
            throw new IllegalStateException("APP_DATA_ENCRYPTION_HASH_KEY_BASE64 must be configured");
        }
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(hashKey, HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(normalize(documentNumber)
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not hash guest document number", exception);
        }
    }

    public boolean isEncryptionConfigured() {
        return activeKey != null;
    }

    public boolean isHashingConfigured() {
        return hashKey != null;
    }

    public static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC)
                .trim()
                .toUpperCase(Locale.ROOT)
                .replaceAll("[\\s-]+", "");
    }

    private void requireActiveEncryptionKey() {
        if (activeKey == null) {
            throw new IllegalStateException("APP_DATA_ENCRYPTION_KEY_BASE64 must be configured");
        }
    }

    private void addPreviousKeys(String encodedKeys) {
        if (encodedKeys == null || encodedKeys.isBlank()) return;
        for (String entry : encodedKeys.split(",")) {
            int separator = entry.indexOf('=');
            if (separator < 1 || separator == entry.length() - 1) {
                throw new IllegalArgumentException("APP_DATA_ENCRYPTION_PREVIOUS_KEYS must use keyId=base64 entries");
            }
            String keyId = normalizeKeyId(entry.substring(0, separator).trim());
            byte[] key = decodeKey(entry.substring(separator + 1).trim(), AES_KEY_BYTES,
                    "APP_DATA_ENCRYPTION_PREVIOUS_KEYS");
            if (decryptionKeys.putIfAbsent(keyId, key) != null) {
                throw new IllegalArgumentException("Guest document encryption key ids must be unique");
            }
        }
    }

    private String normalizeKeyId(String value) {
        String keyId = value == null || value.isBlank() ? "v1" : value.trim();
        if (!keyId.matches("[A-Za-z0-9._-]{1,32}")) {
            throw new IllegalArgumentException("APP_DATA_ENCRYPTION_KEY_ID must be 1 to 32 safe characters");
        }
        return keyId;
    }

    private byte[] decodeKey(String value, int requiredOrMinimumLength, String settingName) {
        if (value == null || value.isBlank()) return null;
        final byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(value.trim());
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(settingName + " must be valid Base64", exception);
        }
        boolean validLength = settingName.equals("APP_DATA_ENCRYPTION_HASH_KEY_BASE64")
                ? decoded.length >= requiredOrMinimumLength
                : decoded.length == requiredOrMinimumLength;
        if (!validLength) {
            throw new IllegalArgumentException(settingName + " has an invalid decoded length");
        }
        return decoded;
    }
}
