package com.platform.shared.image;

/**
 * Validação de imagem por <em>magic bytes</em> — não confia no Content-Type enviado pelo cliente.
 * Compartilhada pelo upload de avatar ({@code AvatarService}) e de imagens de questão ({@code R2StorageService}).
 */
public final class ImageValidation {

    private ImageValidation() {}

    /**
     * Detecta o tipo real da imagem pelos primeiros bytes.
     * JPEG: FF D8 FF | PNG: 89 50 4E 47 | WebP: RIFF....WEBP.
     *
     * @return o content-type ({@code image/jpeg}, {@code image/png}, {@code image/webp}) ou {@code null} se não for imagem suportada.
     */
    public static String detectContentType(byte[] b) {
        if (b == null) return null;
        if (b.length >= 3
            && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (b.length >= 4
            && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b.length >= 12
            && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
            && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    /** Extensão de arquivo canônica para um content-type de imagem (jpg/png/webp). */
    public static String extensionFor(String contentType) {
        if (contentType == null) return "bin";
        return switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> "bin";
        };
    }
}
