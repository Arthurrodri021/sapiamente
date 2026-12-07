package com.platform.modules.platformaccess;

import java.util.Locale;
import java.util.regex.Pattern;

/** Plataforma de onde vem a requisição: aplicativo, navegador no celular ou navegador no computador. */
public enum ClientPlatform {
    APP,
    WEB_MOBILE,
    WEB_DESKTOP;

    /** Cabeçalho enviado pelo app mobile (o web não envia — é classificado pelo User-Agent). */
    public static final String HEADER = "X-Client-Platform";

    private static final Pattern MOBILE_UA = Pattern.compile(
        "Mobi|Android|iPhone|iPod|iPad|Windows Phone|Opera Mini|IEMobile", Pattern.CASE_INSENSITIVE);

    /**
     * Detecta a plataforma. O cabeçalho do app tem prioridade; sem ele, versões antigas do app
     * são reconhecidas pelo User-Agent padrão do Dart ({@code Dart/x.y (dart:io)}), e o resto é
     * navegador: celular quando o User-Agent é mobile, senão desktop.
     */
    public static ClientPlatform detect(String header, String userAgent) {
        if (header != null) {
            String h = header.trim().toUpperCase(Locale.ROOT);
            if (h.startsWith("APP")) return APP;
            if (h.equals("WEB_MOBILE")) return WEB_MOBILE;
            if (h.equals("WEB_DESKTOP")) return WEB_DESKTOP;
        }
        String ua = userAgent == null ? "" : userAgent;
        if (ua.startsWith("Dart/") || ua.contains("dart:io")) return APP;
        return MOBILE_UA.matcher(ua).find() ? WEB_MOBILE : WEB_DESKTOP;
    }
}
