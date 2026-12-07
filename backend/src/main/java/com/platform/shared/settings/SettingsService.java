package com.platform.shared.settings;

import com.platform.shared.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Acesso tipado e com cache aos parâmetros editáveis (tabela app_settings).
 *
 * O cache é carregado na primeira leitura e invalidado a cada atualização (o admin
 * edita raramente). Getters caem no default informado quando a chave não existe ou
 * o valor é inválido — nunca lançam por configuração ausente.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SettingsService {

    private static final String DEFAULT_TIMEZONE = "America/Sao_Paulo";
    /** ID de bloco do AdMob (ca-app-pub-<publisher>/<bloco>) — não confundir com o App ID (usa "~"). */
    private static final Pattern AD_UNIT_ID = Pattern.compile("^ca-app-pub-\\d{16}/\\d{10}$");

    private final AppSettingRepository repository;
    private final Map<String, String> cache = new ConcurrentHashMap<>();
    private volatile boolean loaded = false;

    private void ensureLoaded() {
        if (!loaded) reload();
    }

    public synchronized void reload() {
        Map<String, String> fresh = new ConcurrentHashMap<>();
        repository.findAll().forEach(s -> fresh.put(s.getKey(), s.getValue()));
        cache.clear();
        cache.putAll(fresh);
        loaded = true;
    }

    // ── Getters tipados ─────────────────────────────────────────────────────────

    public String getString(String key, String def) {
        ensureLoaded();
        String v = cache.get(key);
        return (v == null || v.isBlank()) ? def : v.trim();
    }

    public int getInt(String key, int def) {
        try {
            return Integer.parseInt(getString(key, String.valueOf(def)));
        } catch (NumberFormatException e) {
            log.warn("event=setting_invalid_int key={} fallback={}", key, def);
            return def;
        }
    }

    public boolean getBool(String key, boolean def) {
        String v = getString(key, String.valueOf(def));
        return "true".equalsIgnoreCase(v) || "1".equals(v);
    }

    public ZoneId getZone() {
        String v = getString(SettingKeys.TIMEZONE, DEFAULT_TIMEZONE);
        try {
            return ZoneId.of(v);
        } catch (Exception e) {
            log.warn("event=setting_invalid_zone value={} fallback={}", v, DEFAULT_TIMEZONE);
            return ZoneId.of(DEFAULT_TIMEZONE);
        }
    }

    // ── Administração ───────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<AppSetting> listAll() {
        return repository.findAllByOrderByKeyAsc();
    }

    /**
     * Atualiza um parâmetro existente, validando o valor contra o {@code value_type}.
     * Não cria chaves novas (a fonte de verdade do conjunto são as migrations).
     */
    @Transactional
    public AppSetting update(String key, String value, String updatedBy) {
        AppSetting setting = repository.findById(key)
            .orElseThrow(() -> BusinessException.notFound("Configuração"));

        String clean = value == null ? "" : value.trim();
        validate(setting.getValueType(), clean);
        if (key.startsWith(SettingKeys.ADS_APP_UNIT_PREFIX) && !AD_UNIT_ID.matcher(clean).matches()) {
            throw BusinessException.badRequest(
                "ID de bloco do AdMob inválido. Use o formato ca-app-pub-0000000000000000/0000000000");
        }

        setting.setValue(clean);
        setting.setUpdatedAt(Instant.now());
        setting.setUpdatedBy(updatedBy);
        repository.save(setting);

        cache.put(key, clean);
        log.info("event=setting_updated key={} by={}", key, updatedBy);
        return setting;
    }

    private void validate(String valueType, String value) {
        if (value.isBlank()) {
            throw BusinessException.badRequest("Valor não pode ser vazio");
        }
        switch (valueType == null ? "STRING" : valueType.toUpperCase()) {
            case "INT" -> {
                try {
                    Integer.parseInt(value);
                } catch (NumberFormatException e) {
                    throw BusinessException.badRequest("Valor deve ser um número inteiro");
                }
            }
            case "BOOL" -> {
                if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
                    throw BusinessException.badRequest("Valor deve ser true ou false");
                }
            }
            default -> { /* STRING | ENUM: qualquer texto não vazio */ }
        }
    }
}
