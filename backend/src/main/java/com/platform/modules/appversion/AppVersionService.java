package com.platform.modules.appversion;

import com.platform.modules.appversion.dto.AppVersionResponse;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Controle de versão do app mobile (force update gate). Lê a versão mínima/mais recente de
 * {@code app_settings} (editável pelo admin) e decide se a versão enviada pelo app deve ser
 * bloqueada (atualização obrigatória) ou apenas receber um aviso de atualização disponível.
 *
 * <p>Android-first: hoje só há configuração para {@code android}. Outras plataformas recebem
 * resposta permissiva (sem bloqueio) até terem suas próprias chaves.
 */
@Service
@RequiredArgsConstructor
public class AppVersionService {

    private static final String ANDROID = "android";

    private final SettingsService settings;

    public AppVersionResponse check(String platform, String version) {
        String plat = (platform == null || platform.isBlank()) ? ANDROID : platform.trim().toLowerCase();

        String min = settings.getString(SettingKeys.MOBILE_ANDROID_MIN_VERSION, "0.0.0");
        String latest = settings.getString(SettingKeys.MOBILE_ANDROID_LATEST_VERSION, min);
        String url = settings.getString(SettingKeys.MOBILE_ANDROID_UPDATE_URL, "");
        String message = settings.getString(SettingKeys.MOBILE_ANDROID_UPDATE_MESSAGE, "");

        boolean required = false;
        boolean available = false;
        // Só comparamos quando o app informa a sua versão e a plataforma está configurada.
        // Sem versão, ou plataforma não suportada → permissivo (fail-open), nunca bloqueia.
        if (version != null && !version.isBlank() && ANDROID.equals(plat)) {
            required = compare(version, min) < 0;
            available = compare(version, latest) < 0;
        }

        return new AppVersionResponse(plat, min, latest, url, required, available, message);
    }

    /** Compara versões "major.minor.patch" numericamente. Retorna <0, 0 ou >0. */
    static int compare(String a, String b) {
        int[] va = parse(a);
        int[] vb = parse(b);
        int n = Math.max(va.length, vb.length);
        for (int i = 0; i < n; i++) {
            int x = i < va.length ? va[i] : 0;
            int y = i < vb.length ? vb[i] : 0;
            if (x != y) return Integer.compare(x, y);
        }
        return 0;
    }

    /** Quebra "1.0.2+4" / "1.0.2-beta" em segmentos numéricos [1,0,2], ignorando build/pre-release. */
    private static int[] parse(String version) {
        if (version == null || version.isBlank()) return new int[0];
        String core = version.trim().split("\\+")[0];     // descarta o "+build"
        String[] parts = core.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            // mantém só o prefixo numérico de cada segmento ("2-beta" → 2)
            String digits = parts[i].replaceAll("[^0-9].*$", "").trim();
            try {
                out[i] = digits.isEmpty() ? 0 : Integer.parseInt(digits);
            } catch (NumberFormatException e) {
                out[i] = 0;
            }
        }
        return out;
    }
}
