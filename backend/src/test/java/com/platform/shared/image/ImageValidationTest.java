package com.platform.shared.image;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class ImageValidationTest {

    @Test
    void detectsJpegByMagicBytes() {
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};
        assertThat(ImageValidation.detectContentType(jpeg)).isEqualTo("image/jpeg");
    }

    @Test
    void detectsPngByMagicBytes() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G'};
        assertThat(ImageValidation.detectContentType(png)).isEqualTo("image/png");
    }

    @Test
    void detectsWebpByMagicBytes() {
        byte[] webp = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};
        assertThat(ImageValidation.detectContentType(webp)).isEqualTo("image/webp");
    }

    @Test
    void rejectsNonImageContent() {
        assertThat(ImageValidation.detectContentType("não é imagem".getBytes(StandardCharsets.UTF_8))).isNull();
        assertThat(ImageValidation.detectContentType(null)).isNull();
        assertThat(ImageValidation.detectContentType(new byte[]{1, 2})).isNull();
    }

    @Test
    void mapsContentTypeToExtension() {
        assertThat(ImageValidation.extensionFor("image/jpeg")).isEqualTo("jpg");
        assertThat(ImageValidation.extensionFor("image/png")).isEqualTo("png");
        assertThat(ImageValidation.extensionFor("image/webp")).isEqualTo("webp");
        assertThat(ImageValidation.extensionFor("application/pdf")).isEqualTo("bin");
        assertThat(ImageValidation.extensionFor(null)).isEqualTo("bin");
    }
}
