package com.platform.modules.admin.pdf;

/**
 * Imagem embutida extraída de um PDF, já normalizada para PNG.
 *
 * @param name        nome do arquivo sugerido (ex.: {@code enem_2025_d1_img3.png}); vira a key R2 {@code questions/<name>}
 * @param bytes       conteúdo do PNG
 * @param contentType tipo MIME (sempre {@code image/png} nesta fase)
 */
public record ExtractedImage(
    String name,
    byte[] bytes,
    String contentType
) {}
