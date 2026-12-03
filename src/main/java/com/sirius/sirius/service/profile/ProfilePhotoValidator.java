package com.sirius.sirius.service.profile;

import com.sirius.sirius.exception.ValidationException;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

final class ProfilePhotoValidator {

    static final long MAX_PHOTO_BYTES = 5L * 1024 * 1024;
    static final int MAX_IMAGE_DIMENSION = 4096;
    static final long MAX_IMAGE_PIXELS = 16_777_216L; // 4096x4096
    private static final Set<String> ALLOWED_FORMATS = Set.of("jpeg", "png", "gif");

    record ValidatedPhoto(byte[] bytes, String contentType) {}

    private ProfilePhotoValidator() {}

    static ValidatedPhoto validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException("Файл фото не може бути порожнім");
        }
        if (file.getSize() > MAX_PHOTO_BYTES) {
            throw new ValidationException("Розмір фото не повинен перевищувати 5 МБ");
        }

        final byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ValidationException("Не вдалося прочитати файл фото");
        }
        if (bytes.length == 0 || bytes.length > MAX_PHOTO_BYTES) {
            throw new ValidationException("Розмір фото не повинен перевищувати 5 МБ");
        }

        String detectedFormat = detectFormat(bytes);
        if (detectedFormat == null || !ALLOWED_FORMATS.contains(detectedFormat)) {
            throw new ValidationException("Підтримуються лише зображення JPEG, PNG або GIF");
        }

        String canonicalFormat = readAndValidateImage(bytes, detectedFormat);
        return new ValidatedPhoto(bytes, contentTypeFor(canonicalFormat));
    }

    private static String detectFormat(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return "jpeg";
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                && (bytes[4] & 0xFF) == 0x0D && (bytes[5] & 0xFF) == 0x0A && (bytes[6] & 0xFF) == 0x1A && (bytes[7] & 0xFF) == 0x0A) {
            return "png";
        }
        if (bytes.length >= 6
                && bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == '8'
                && (bytes[4] == '7' || bytes[4] == '9') && bytes[5] == 'a') {
            return "gif";
        }
        return null;
    }

    private static String readAndValidateImage(byte[] bytes, String expectedFormat) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) {
                throw new ValidationException("Файл не є підтримуваним зображенням");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            while (readers.hasNext()) {
                ImageReader reader = readers.next();
                try {
                    String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                    if (!isCompatibleFormat(expectedFormat, format)) {
                        continue;
                    }
                    reader.setInput(input, true, true);
                    int width = reader.getWidth(0);
                    int height = reader.getHeight(0);
                    validateDimensions(width, height);
                    if (reader.read(0) == null) {
                        throw new ValidationException("Файл не є коректним зображенням");
                    }
                    return expectedFormat;
                } catch (ValidationException e) {
                    throw e;
                } catch (RuntimeException | IOException e) {
                    // try next reader
                } finally {
                    reader.dispose();
                }
            }
        } catch (ValidationException e) {
            throw e;
        } catch (IOException e) {
            throw new ValidationException("Файл не є коректним зображенням");
        }
        throw new ValidationException("Файл не є коректним зображенням");
    }

    private static boolean isCompatibleFormat(String expected, String actual) {
        if (expected.equals(actual)) return true;
        return expected.equals("jpeg") && (actual.equals("jpg") || actual.equals("jpeg"));
    }

    private static void validateDimensions(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new ValidationException("Файл не є коректним зображенням");
        }
        if (width > MAX_IMAGE_DIMENSION || height > MAX_IMAGE_DIMENSION) {
            throw new ValidationException("Розміри зображення перевищують дозволений ліміт");
        }
        long pixels = (long) width * (long) height;
        if (pixels > MAX_IMAGE_PIXELS) {
            throw new ValidationException("Зображення має надто велику кількість пікселів");
        }
    }

    private static String contentTypeFor(String format) {
        return switch (format) {
            case "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "gif" -> "image/gif";
            default -> throw new ValidationException("Підтримуються лише зображення JPEG, PNG або GIF");
        };
    }
}
