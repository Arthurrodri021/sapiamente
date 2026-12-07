package com.platform.modules.storage;

import com.platform.config.R2Config;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.net.URI;
import java.util.Collection;

/**
 * Armazenamento das imagens de questões no Cloudflare R2 (API S3-compatível).
 *
 * Sem credenciais (perfil {@code test} ou ambiente sem {@code platform.r2.*}) opera em
 * <strong>modo no-op</strong>: {@link #put} apenas devolve a URL pública e nada é gravado,
 * mantendo o boot/test verdes — mesmo padrão de Asaas/Brevo.
 *
 * Leitura é pública via CDN; o backend só grava/apaga (token S3 com Object Read &amp; Write).
 */
@Slf4j
@Service
public class R2StorageService {

    /** Limite por imagem de questão. */
    public static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024; // 5 MB

    private final R2Config config;
    private S3Client client; // null quando desativado (sem credenciais)

    public R2StorageService(R2Config config) {
        this.config = config;
    }

    @PostConstruct
    void init() {
        if (!config.isEnabled()) {
            log.warn("[R2] Não configurado (platform.r2.*) — armazenamento de imagens desativado (no-op).");
            return;
        }
        this.client = S3Client.builder()
            .endpointOverride(URI.create(config.endpoint()))
            .region(Region.of("auto"))
            .credentialsProvider(StaticCredentialsProvider.create(
                AwsBasicCredentials.create(config.getAccessKeyId(), config.getSecretAccessKey())))
            // Endpoint custom do R2 funciona melhor em path-style.
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .build();
        log.info("[R2] Cliente S3 inicializado bucket={} publicBase={}",
            config.getBucket(), config.getPublicBaseUrl().isBlank() ? "(não definido)" : config.getPublicBaseUrl());
    }

    @PreDestroy
    void close() {
        if (client != null) client.close();
    }

    public boolean isEnabled() {
        return client != null;
    }

    /**
     * Grava o objeto e devolve a URL pública ({@code publicBaseUrl/key}).
     * No-op quando desativado (devolve a URL pública assim mesmo, para o caller persistir a referência).
     */
    public String put(String key, byte[] bytes, String contentType) {
        if (client == null) {
            log.warn("[R2] put ignorado (storage desativado) key={}", key);
            return publicUrl(key);
        }
        client.putObject(
            PutObjectRequest.builder()
                .bucket(config.getBucket())
                .key(key)
                .contentType(contentType)
                .cacheControl(config.getCacheControl())
                .build(),
            RequestBody.fromBytes(bytes));
        log.info("event=r2_put key={} content_type={} size_bytes={}", key, contentType, bytes.length);
        return publicUrl(key);
    }

    public void delete(String key) {
        if (client == null) return;
        client.deleteObject(b -> b.bucket(config.getBucket()).key(key));
        log.info("event=r2_delete key={}", key);
    }

    public void deleteKeys(Collection<String> keys) {
        if (keys == null) return;
        keys.forEach(this::delete);
    }

    /** {@code publicBaseUrl/key}; se a base não estiver definida, devolve apenas a key. */
    public String publicUrl(String key) {
        String base = config.getPublicBaseUrl();
        if (base == null || base.isBlank()) return key;
        return base.replaceAll("/+$", "") + "/" + key;
    }
}
