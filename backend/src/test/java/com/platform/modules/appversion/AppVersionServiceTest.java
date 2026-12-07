package com.platform.modules.appversion;

import com.platform.modules.appversion.dto.AppVersionResponse;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class AppVersionServiceTest {

    @Mock SettingsService settings;
    @InjectMocks AppVersionService service;

    /** Configura min/latest; URL e mensagem ficam com defaults. */
    private void config(String min, String latest) {
        lenient().when(settings.getString(eq(SettingKeys.MOBILE_ANDROID_MIN_VERSION), anyString())).thenReturn(min);
        lenient().when(settings.getString(eq(SettingKeys.MOBILE_ANDROID_LATEST_VERSION), anyString())).thenReturn(latest);
        lenient().when(settings.getString(eq(SettingKeys.MOBILE_ANDROID_UPDATE_URL), anyString())).thenReturn("https://play/store");
        lenient().when(settings.getString(eq(SettingKeys.MOBILE_ANDROID_UPDATE_MESSAGE), anyString())).thenReturn("Atualize o app.");
    }

    @Test
    void bloqueiaVersaoAbaixoDaMinima() {
        config("1.1.0", "1.1.0");
        AppVersionResponse r = service.check("android", "1.0.2");
        assertThat(r.updateRequired()).isTrue();
        assertThat(r.updateUrl()).isEqualTo("https://play/store");
    }

    @Test
    void permiteVersaoIgualOuAcimaDaMinima() {
        config("1.0.0", "1.0.0");
        assertThat(service.check("android", "1.0.2").updateRequired()).isFalse();
        assertThat(service.check("android", "1.0.0").updateRequired()).isFalse();
    }

    @Test
    void sugereAtualizacaoSemBloquear() {
        config("1.0.0", "1.1.0");
        AppVersionResponse r = service.check("android", "1.0.2");
        assertThat(r.updateRequired()).isFalse();
        assertThat(r.updateAvailable()).isTrue();
    }

    @Test
    void ignoraSufixoDeBuild() {
        config("1.0.2", "1.0.2");
        // "1.0.2+4" deve ser tratado como 1.0.2 → não exige atualização
        assertThat(service.check("android", "1.0.2+4").updateRequired()).isFalse();
    }

    @Test
    void semVersaoNuncaBloqueia() {
        config("9.9.9", "9.9.9");
        AppVersionResponse r = service.check("android", null);
        assertThat(r.updateRequired()).isFalse();
        assertThat(r.updateAvailable()).isFalse();
    }

    @Test
    void plataformaNaoSuportadaNaoBloqueia() {
        config("9.9.9", "9.9.9");
        // iOS ainda não tem configuração → permissivo mesmo com versão antiga
        assertThat(service.check("ios", "1.0.0").updateRequired()).isFalse();
    }

    @Test
    void comparacaoNumericaNaoLexicografica() {
        // 1.10.0 > 1.9.0 (numérico), não "1.10" < "1.9" (texto)
        assertThat(AppVersionService.compare("1.10.0", "1.9.0")).isGreaterThan(0);
        assertThat(AppVersionService.compare("1.0.0", "1.0.0")).isZero();
        assertThat(AppVersionService.compare("2.0.0", "1.9.9")).isGreaterThan(0);
    }
}
