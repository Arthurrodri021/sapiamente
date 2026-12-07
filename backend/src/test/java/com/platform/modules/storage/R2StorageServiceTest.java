package com.platform.modules.storage;

import com.platform.config.R2Config;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Cobre o modo no-op (sem credenciais) e a montagem da URL pública.
 * O caminho com S3 real não é exercido aqui (sem rede); a orquestração de {@code put}
 * é coberta no {@code AdminProvaServiceTest} com o storage mockado.
 */
class R2StorageServiceTest {

    private R2StorageService noopService(String publicBase) {
        R2Config config = new R2Config();
        config.setPublicBaseUrl(publicBase); // credenciais vazias => desativado
        R2StorageService service = new R2StorageService(config);
        service.init(); // não cria cliente quando desativado
        return service;
    }

    @Test
    void disabledWhenCredentialsMissing() {
        R2StorageService service = noopService("");
        assertThat(service.isEnabled()).isFalse();
    }

    @Test
    void putIsNoopAndReturnsPublicUrlWhenDisabled() {
        R2StorageService service = noopService("https://cdn.example.com");
        String url = service.put("questions/CODE.jpg", new byte[]{1, 2, 3}, "image/jpeg");
        assertThat(url).isEqualTo("https://cdn.example.com/questions/CODE.jpg");
    }

    @Test
    void publicUrlReturnsKeyWhenBaseMissing() {
        R2StorageService service = noopService("");
        assertThat(service.publicUrl("questions/CODE.jpg")).isEqualTo("questions/CODE.jpg");
    }

    @Test
    void publicUrlTrimsTrailingSlashesOnBase() {
        R2StorageService service = noopService("https://cdn.example.com///");
        assertThat(service.publicUrl("questions/A.png")).isEqualTo("https://cdn.example.com/questions/A.png");
    }

    @Test
    void deleteIsSafeWhenDisabled() {
        R2StorageService service = noopService("");
        assertThatCode(() -> {
            service.delete("questions/A.jpg");
            service.deleteKeys(java.util.List.of("questions/A.jpg", "questions/B.png"));
            service.deleteKeys(null);
        }).doesNotThrowAnyException();
    }

    @Test
    void endpointIsBuiltFromAccountId() {
        R2Config config = new R2Config();
        config.setAccountId("abc123");
        assertThat(config.endpoint()).isEqualTo("https://abc123.r2.cloudflarestorage.com");
    }

    @Test
    void defaultCacheControlIsRevalidatableNotImmutable() {
        // O overwrite (re-upload na mesma key) só aparece se o objeto NÃO for immutable.
        R2Config config = new R2Config();
        assertThat(config.getCacheControl()).doesNotContain("immutable");
        assertThat(config.getCacheControl()).contains("must-revalidate");
    }

    @Test
    void cacheControlIsConfigurable() {
        R2Config config = new R2Config();
        config.setCacheControl("public, max-age=60");
        assertThat(config.getCacheControl()).isEqualTo("public, max-age=60");
    }

    @Test
    void isEnabledRequiresAllCredentials() {
        R2Config config = new R2Config();
        config.setAccountId("abc");
        config.setAccessKeyId("key");
        assertThat(config.isEnabled()).isFalse(); // falta o secret
        config.setSecretAccessKey("secret");
        assertThat(config.isEnabled()).isTrue();
    }
}
