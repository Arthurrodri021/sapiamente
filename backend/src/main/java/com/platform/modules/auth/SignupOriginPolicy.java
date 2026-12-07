package com.platform.modules.auth;

import com.platform.modules.auth.dto.SignupOrigin;
import com.platform.shared.entity.User;

import java.net.URI;
import java.util.Locale;

/** Limpa a origem do cadastro antes de gravar no usuário (só texto curto e sem caracteres de controle). */
final class SignupOriginPolicy {

    private SignupOriginPolicy() {}

    /** Grava a origem no usuário novo. Nulo/vazio = cadastro direto (nada gravado). */
    static void applyTo(User user, SignupOrigin origin) {
        if (origin == null) return;
        user.setSignupSource(lower(clean(origin.source(), 100)));
        user.setSignupMedium(lower(clean(origin.medium(), 100)));
        user.setSignupCampaign(clean(origin.campaign(), 150));
        user.setSignupReferrer(referrerHost(origin.referrer()));
    }

    static String clean(String value, int max) {
        if (value == null) return null;
        String v = value.replaceAll("\\p{Cntrl}", "").trim();
        if (v.isEmpty()) return null;
        return v.length() > max ? v.substring(0, max) : v;
    }

    /** Guarda só o domínio do site de referência (sem caminho/parâmetros, que podem ter dados pessoais). */
    static String referrerHost(String referrer) {
        String r = clean(referrer, 2000);
        if (r == null) return null;
        try {
            String host = URI.create(r.contains("://") ? r : "https://" + r).getHost();
            if (host == null || host.isBlank()) return null;
            host = host.toLowerCase(Locale.ROOT);
            if (host.startsWith("www.")) host = host.substring(4);
            return clean(host, 255);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String lower(String v) {
        return v == null ? null : v.toLowerCase(Locale.ROOT);
    }
}
