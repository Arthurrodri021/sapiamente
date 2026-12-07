package com.platform.shared.security.turnstile;

import com.platform.config.TurnstileConfig;
import com.platform.shared.security.ClientIp;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

/**
 * Verificação anti-bot (Cloudflare Turnstile) dos fluxos sensíveis de auth
 * (cadastro, login, recuperação e reset de senha).
 *
 * No-op quando o Turnstile está desativado (secret em branco) — não afeta dev nem o
 * perfil {@code test}. Complementa o rate limit por IP (que não pega abuso distribuído).
 *
 * <p><b>Só para o site (navegador).</b> O app mobile não tem o widget Turnstile e não manda o
 * token; exigir dele quebraria login/cadastro/recuperação no app. Como o navegador SEMPRE envia
 * o header {@code Origin} numa chamada cross-origin (sapiamente.com → api.sapiamente.com) e o app
 * (Dio) não envia, só exigimos o token quando há {@code Origin}. LIMITAÇÃO conhecida e aceita:
 * um bot que omita o {@code Origin} (ex.: curl) escapa da verificação — a proteção é contra
 * automação via navegador; o rate limit por IP segue valendo para todos. Fechar de vez exige o
 * Turnstile (ou Play Integrity) no app.
 */
@Service
@RequiredArgsConstructor
public class TurnstileService {

    private final TurnstileConfig config;
    private final TurnstileApi api;

    /**
     * Valida o token do widget enviado pelo cliente (header {@code cf-turnstile-response}).
     * Lança HTTP 400 se o Turnstile está ativo e o token está ausente ou inválido.
     * Não faz nada se o Turnstile está desativado.
     */
    public void verifyOrThrow(String token) {
        if (!config.isEnabled() || !isBrowserRequest()) {
            return;
        }
        if (token == null || token.isBlank() || !api.verify(token, ClientIp.fromCurrentRequest())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Falha na verificação de segurança. Recarregue a página e tente novamente.");
        }
    }

    /**
     * Requisição de navegador = tem header {@code Origin}. Sem contexto de requisição (chamada
     * fora do fluxo HTTP), trata como navegador — falha para o lado seguro (exige o token).
     */
    private static boolean isBrowserRequest() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes sra)) {
            return true;
        }
        HttpServletRequest req = sra.getRequest();
        String origin = req.getHeader("Origin");
        return origin != null && !origin.isBlank();
    }
}
