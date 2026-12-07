package com.platform.modules.analytics;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Catálogo FECHADO de eventos de uso: só estes nomes e estas propriedades são gravados; o resto é
 * descartado em silêncio. Evita que o cliente vire um canal de texto livre (dado pessoal, lixo,
 * abuso) e mantém a tabela consultável. Mudou o front/app? Acrescente aqui primeiro.
 */
public final class AnalyticsEventCatalog {

    public static final String PAGE_VIEW = "page_view";
    /** Tela de planos aberta; {@code from} = de onde veio (paywall, topo, perfil, anúncio...). */
    public static final String PLANS_VIEWED = "plans_viewed";
    /** Um limite do Free apareceu; {@code reason} = score_locked | no_coins | no_hearts | trilha_premium. */
    public static final String PAYWALL_SHOWN = "paywall_shown";
    /** Clicou em pagar e o gateway devolveu o link; {@code kind} = plan | coins. */
    public static final String CHECKOUT_STARTED = "checkout_started";
    /** Voltou do gateway para o site ({@code status} = success). */
    public static final String CHECKOUT_RETURNED = "checkout_returned";
    /** Saiu do simulado sem finalizar; {@code reason} = pause | leave. */
    public static final String SIMULADO_EXIT = "simulado_exit";
    /** Abertura do app (reservado para o app mobile). */
    public static final String APP_OPEN = "app_open";

    private static final Map<String, Set<String>> ALLOWED = Map.of(
        PAGE_VIEW, Set.of(),
        PLANS_VIEWED, Set.of("from"),
        PAYWALL_SHOWN, Set.of("reason"),
        CHECKOUT_STARTED, Set.of("kind", "plan", "pack", "coupon"),
        CHECKOUT_RETURNED, Set.of("kind", "status"),
        SIMULADO_EXIT, Set.of("reason", "answered", "total", "question"),
        APP_OPEN, Set.of("version"));

    /** Valor de texto aceito: identificador curto, sem espaços (nada de texto livre). */
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_.:/-]{1,60}");
    private static final Pattern UUID_SEGMENT = Pattern.compile(
        "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern NUMERIC_SEGMENT = Pattern.compile("\\d+");
    private static final Pattern PATH_SEGMENT = Pattern.compile("[A-Za-z0-9_.-]{1,80}");

    private AnalyticsEventCatalog() {}

    public static boolean isKnown(String event) {
        return event != null && ALLOWED.containsKey(event);
    }

    /**
     * Mantém só as propriedades do catálogo daquele evento, com valor curto: texto-identificador,
     * inteiro (0–100.000) ou booleano. Retorna {@code null} quando não sobra nada.
     */
    public static Map<String, Object> sanitizeProperties(String event, Map<String, Object> raw) {
        if (raw == null || raw.isEmpty()) return null;
        Set<String> allowed = ALLOWED.getOrDefault(event, Set.of());
        Map<String, Object> out = new LinkedHashMap<>();
        raw.forEach((k, v) -> {
            if (!allowed.contains(k) || v == null) return;
            if (v instanceof Boolean b) {
                out.put(k, b);
            } else if (v instanceof Number n) {
                long l = n.longValue();
                if (l >= 0 && l <= 100_000) out.put(k, l);
            } else if (v instanceof String s && TOKEN.matcher(s).matches()) {
                out.put(k, s);
            }
        });
        return out.isEmpty() ? null : out;
    }

    /**
     * Caminho da tela sem query/fragmento e com ids trocados por {@code :id} (agrupa "a mesma tela").
     * Rejeita o admin (uso interno) e qualquer coisa fora do formato. {@code null} = descartar.
     */
    public static String normalizePath(String path) {
        if (path == null || path.isBlank() || !path.startsWith("/")) return null;
        String p = path.split("[?#]", 2)[0];
        if (p.length() > 200) return null;
        StringBuilder sb = new StringBuilder();
        for (String seg : p.split("/")) {
            if (seg.isEmpty()) continue;
            if (!PATH_SEGMENT.matcher(seg).matches() && !UUID_SEGMENT.matcher(seg).matches()) return null;
            sb.append('/').append(UUID_SEGMENT.matcher(seg).matches() || NUMERIC_SEGMENT.matcher(seg).matches() ? ":id" : seg);
        }
        String out = sb.isEmpty() ? "/" : sb.toString();
        return out.equals("/admin") || out.startsWith("/admin/") ? null : out;
    }
}
