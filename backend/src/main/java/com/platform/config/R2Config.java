package com.platform.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuração do Cloudflare R2 (armazenamento das imagens de questões).
 *
 * R2 expõe uma API S3-compatível: o {@code R2StorageService} usa o AWS SDK v2 apontado
 * para {@link #endpoint()}. Credenciais em branco => storage desativado (no-op),
 * espelhando o padrão de Asaas/Brevo — o boot e o perfil {@code test} sobem sem R2.
 *
 * Leitura das imagens é pública via CDN ({@link #getPublicBaseUrl()}), não pelo backend.
 */
@Data
@Component
@ConfigurationProperties(prefix = "platform.r2")
public class R2Config {

    /** ID da conta Cloudflare (compõe o endpoint S3). */
    private String accountId = "";

    /** Access Key ID do token S3 da API R2. NUNCA deve ser logada. */
    private String accessKeyId = "";

    /** Secret Access Key do token S3 da API R2. NUNCA deve ser logada. */
    private String secretAccessKey = "";

    /** Nome do bucket onde as imagens são gravadas. */
    private String bucket = "answer-questions";

    /** Base pública (domínio custom/CDN) para montar a URL das imagens. Vazio => devolve só a key. */
    private String publicBaseUrl = "";

    /**
     * Cache-Control gravado nos objetos de imagem. Propositalmente <strong>sem {@code immutable}</strong>
     * e com TTL curto para que um re-upload (overwrite na mesma key) seja refletido — a CDN/navegador
     * revalidam por ETag após o TTL e buscam os novos bytes. O antigo {@code immutable, max-age=1 ano}
     * fazia a imagem trocada nunca aparecer. Ajustável por ambiente (env {@code R2_CACHE_CONTROL}).
     */
    private String cacheControl = "public, max-age=300, must-revalidate";

    public boolean isEnabled() {
        return !accountId.isBlank() && !accessKeyId.isBlank()
            && !secretAccessKey.isBlank() && !bucket.isBlank();
    }

    public String endpoint() {
        return "https://" + accountId + ".r2.cloudflarestorage.com";
    }
}
