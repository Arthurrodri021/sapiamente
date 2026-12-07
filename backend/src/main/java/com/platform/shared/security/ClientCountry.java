package com.platform.shared.security;

import jakarta.servlet.http.HttpServletRequest;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * País do cliente (ISO 3166-1 alpha-2, ex.: "BR") a partir do cabeçalho {@code CF-IPCountry},
 * que a Cloudflare preenche pela geolocalização do IP. Guardamos só o país, nunca o IP.
 *
 * A origem só é alcançável pelo túnel da Cloudflare, então o cabeçalho não vem do cliente.
 * Fora da Cloudflare (dev local) ele não existe e o país fica {@code null}.
 * Valores especiais da Cloudflare ({@code XX} = desconhecido, {@code T1} = Tor) viram {@code null}.
 */
public final class ClientCountry {

    public static final String HEADER = "CF-IPCountry";
    private static final Pattern ISO_ALPHA2 = Pattern.compile("[A-Z]{2}");

    private ClientCountry() {}

    public static String from(HttpServletRequest request) {
        return request == null ? null : normalize(request.getHeader(HEADER));
    }

    static String normalize(String raw) {
        if (raw == null) return null;
        String cc = raw.trim().toUpperCase(Locale.ROOT);
        if (!ISO_ALPHA2.matcher(cc).matches() || cc.equals("XX")) return null;
        return cc;
    }
}
