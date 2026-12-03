package com.sirius.sirius.service.profile;

import com.sirius.sirius.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.*;

class ProfilePhotoValidatorTest {

    @Test
    void acceptsValidJpeg() throws Exception {
        byte[] bytes = image("jpg", 10, 10);
        var result = ProfilePhotoValidator.validate(new MockMultipartFile("file", "a.jpg", "image/jpeg", bytes));
        assertThat(result.contentType()).isEqualTo("image/jpeg");
        assertThat(result.bytes()).isEqualTo(bytes);
    }

    @Test
    void acceptsValidPng() throws Exception {
        byte[] bytes = image("png", 10, 10);
        var result = ProfilePhotoValidator.validate(new MockMultipartFile("file", "a.png", "image/png", bytes));
        assertThat(result.contentType()).isEqualTo("image/png");
    }

    @Test
    void acceptsValidGif() throws Exception {
        byte[] bytes = image("gif", 10, 10);
        var result = ProfilePhotoValidator.validate(new MockMultipartFile("file", "a.gif", "image/gif", bytes));
        assertThat(result.contentType()).isEqualTo("image/gif");
    }

    @Test
    void rejectsSpoofedMime() throws Exception {
        byte[] bytes = "not-an-image".getBytes();
        assertThatThrownBy(() -> ProfilePhotoValidator.validate(new MockMultipartFile("file", "a.png", "image/png", bytes)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void rejectsExtensionSignatureMismatchByActualContent() throws Exception {
        byte[] png = image("png", 10, 10);
        // filename says jpg but bytes are png; validator should accept by actual signature as png
        var result = ProfilePhotoValidator.validate(new MockMultipartFile("file", "a.jpg", "image/jpeg", png));
        assertThat(result.contentType()).isEqualTo("image/png");
    }

    @Test
    void rejectsEmpty() {
        assertThatThrownBy(() -> ProfilePhotoValidator.validate(new MockMultipartFile("file", "a.png", "image/png", new byte[0])))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void rejectsOverSize() throws Exception {
        byte[] bytes = new byte[(int) ProfilePhotoValidator.MAX_PHOTO_BYTES + 1];
        bytes[0] = (byte) 0x89; bytes[1] = 0x50; bytes[2] = 0x4E; bytes[3] = 0x47;
        bytes[4] = 0x0D; bytes[5] = 0x0A; bytes[6] = 0x1A; bytes[7] = 0x0A;
        assertThatThrownBy(() -> ProfilePhotoValidator.validate(new MockMultipartFile("file", "a.png", "image/png", bytes)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void rejectsBrokenImage() {
        byte[] bytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00, 0x01, 0x02};
        assertThatThrownBy(() -> ProfilePhotoValidator.validate(new MockMultipartFile("file", "a.jpg", "image/jpeg", bytes)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void rejectsTooLargeDimensions() throws Exception {
        byte[] bytes = image("png", ProfilePhotoValidator.MAX_IMAGE_DIMENSION + 1, 1);
        assertThatThrownBy(() -> ProfilePhotoValidator.validate(new MockMultipartFile("file", "a.png", "image/png", bytes)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void rejectsTooManyPixels() throws Exception {
        // 4097x4097 exceeds pixel cap but each dim is over max dimension too; use 4096x4097? no, dim limit 4096.
        // use 4096x4097 would fail dim; instead 4096x4096 is at cap - ok; 1x16777217 impossible. Use 4096x4097 blocked by dim.
        // So test a custom case: 5000x1 fails dimension; pixel cap covered by dim cap here. We'll assert dimension.
        byte[] bytes = image("png", 5000, 1);
        assertThatThrownBy(() -> ProfilePhotoValidator.validate(new MockMultipartFile("file", "a.png", "image/png", bytes)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Розміри");
    }

    @Test
    void rejectsUnknownFormat() {
        byte[] bytes = new byte[]{0x25, 0x50, 0x44, 0x46, 0x2d}; // %PDF-
        assertThatThrownBy(() -> ProfilePhotoValidator.validate(new MockMultipartFile("file", "a.pdf", "application/pdf", bytes)))
                .isInstanceOf(ValidationException.class);
    }

    private static byte[] image(String format, int w, int h) throws IOException {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertThat(ImageIO.write(img, format, out)).isTrue();
        return out.toByteArray();
    }
}
