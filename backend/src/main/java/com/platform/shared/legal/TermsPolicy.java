package com.platform.shared.legal;

/**
 * Versão vigente dos Termos de Uso / Política de Privacidade.
 *
 * <p>Ao publicar uma nova versão dos termos, incremente {@link #CURRENT_VERSION}: todos os usuários
 * cujo {@code users.terms_version} for diferente voltam a ver o modal de aceite no próximo acesso
 * (o cálculo de "aceitou?" compara a versão gravada com esta).</p>
 */
public final class TermsPolicy {

    /** Versão atual dos termos. Bump manual a cada revisão relevante do texto. */
    public static final String CURRENT_VERSION = "1.0";

    private TermsPolicy() {}

    /** Verdadeiro se a versão aceita pelo usuário é a vigente. */
    public static boolean isAccepted(String acceptedVersion) {
        return CURRENT_VERSION.equals(acceptedVersion);
    }
}
