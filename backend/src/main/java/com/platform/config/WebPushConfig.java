package com.platform.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuração das notificações push no navegador (Web Push W3C + VAPID, RFC 8291/8292).
 *
 * Chaves em branco => envio desativado (no-op), espelhando o padrão de Asaas/Brevo/R2: o boot e o
 * perfil {@code test} sobem sem chave e nada quebra. Para gerar um par VAPID:
 * {@code npx web-push generate-vapid-keys} (public = ponto P-256 não comprimido, 65 bytes;
 * private = escalar de 32 bytes; ambos em base64url).
 */
@Data
@Component
@ConfigurationProperties(prefix = "platform.webpush")
public class WebPushConfig {

    /** Chave pública VAPID (base64url). Também é entregue ao navegador no subscribe. */
    private String publicKey = "";

    /** Chave privada VAPID (base64url). NUNCA deve ser logada/commitada. */
    private String privateKey = "";

    /** Contato do remetente exigido pela RFC 8292 (mailto: ou https:). */
    private String subject = "mailto:contato@sapiamente.com";

    /** Por quanto tempo o push service guarda a mensagem se o navegador estiver offline (segundos). */
    private int ttlSeconds = 86_400;

    /**
     * Hosts de push service aceitos no subscribe (sufixo do host). Proteção contra SSRF: o backend
     * faz POST no endpoint informado pelo navegador, então só aceitamos os push services conhecidos.
     * Chrome/Opera/Samsung → FCM; Edge → WNS; Firefox → Mozilla autopush; Safari → Apple.
     */
    private List<String> allowedHosts = new ArrayList<>(List.of(
        "fcm.googleapis.com",
        "android.googleapis.com",
        "updates.push.services.mozilla.com",
        "push.services.mozilla.com",
        "notify.windows.com",
        "push.apple.com"
    ));

    public boolean isEnabled() {
        return publicKey != null && !publicKey.isBlank() && privateKey != null && !privateKey.isBlank();
    }
}
