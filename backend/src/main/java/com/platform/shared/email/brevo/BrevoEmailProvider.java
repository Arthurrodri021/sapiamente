package com.platform.shared.email.brevo;

import com.platform.config.EmailConfig;
import com.platform.shared.email.EmailProvider;
import com.platform.shared.email.brevo.dto.BrevoEmailRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Implementação real de EmailProvider via API transacional do Brevo.
 * Ativo apenas quando platform.email.brevo-api-key está preenchida (dev OU prod);
 * @Primary para vencer o MockEmailProvider no perfil dev quando a chave existir.
 *
 * Falhas de envio são logadas e NÃO propagadas: um problema no Brevo não deve
 * derrubar cadastro/login/reset (o e-mail é best-effort no caminho da requisição).
 */
@Slf4j
@Component
@Primary
@Conditional(BrevoEnabledCondition.class)
@RequiredArgsConstructor
public class BrevoEmailProvider implements EmailProvider {

    private final BrevoApi brevoApi;
    private final EmailConfig config;

    @Override
    public void sendPasswordReset(String to, String token) {
        String link = config.getAppBaseUrl() + "/auth/reset-password?token=" + token;
        send(to, "Redefinição de senha",
            paragraph("Recebemos um pedido para redefinir sua senha.")
                + button(link, "Redefinir senha")
                + paragraph("Se você não solicitou, ignore este e-mail. O link expira em breve."));
    }

    @Override
    public void sendEmailConfirmation(String to, String token) {
        String link = config.getAppBaseUrl() + "/auth/confirm-email?token=" + token;
        send(to, "Confirme seu e-mail",
            paragraph("Bem-vindo! Confirme seu e-mail para ativar sua conta.")
                + button(link, "Confirmar e-mail")
                + paragraph("Se você não criou esta conta, ignore este e-mail."));
    }

    @Override
    public void sendWelcome(String to, String name) {
        send(to, "Bem-vindo ao Sapiamente",
            paragraph("Olá, " + escape(name) + "!")
                + paragraph("Sua conta está pronta. Bons estudos e bons simulados!"));
    }

    @Override
    public void sendPasswordChanged(String to) {
        send(to, "Sua senha foi alterada",
            paragraph("A senha da sua conta foi alterada com sucesso.")
                + paragraph("Se não foi você, redefina sua senha imediatamente e contate o suporte."));
    }

    @Override
    public void sendLoginAlert(String to, String ipAddress) {
        send(to, "Novo acesso à sua conta",
            paragraph("Detectamos um novo acesso à sua conta a partir do IP " + escape(ipAddress) + ".")
                + paragraph("Se foi você, nenhuma ação é necessária."));
    }

    @Override
    public void sendEmailChangeVerification(String newEmail, String token) {
        String link = config.getAppBaseUrl() + "/auth/confirm-email-change?token=" + token;
        send(newEmail, "Confirme seu novo e-mail",
            paragraph("Confirme este endereço para concluir a alteração de e-mail da sua conta.")
                + button(link, "Confirmar novo e-mail")
                + paragraph("Se você não solicitou, ignore este e-mail."));
    }

    @Override
    public void sendEmailChangeNotification(String oldEmail, String newEmail) {
        send(oldEmail, "Seu e-mail foi alterado",
            paragraph("O e-mail da sua conta foi alterado para " + escape(newEmail) + ".")
                + paragraph("Se não foi você, contate o suporte imediatamente."));
    }

    @Override
    public void sendSubscriptionActivated(String to, String planName) {
        send(to, "Sua assinatura está ativa",
            paragraph("Pagamento confirmado! Seu plano <strong>" + escape(planName) + "</strong> já está ativo.")
                + paragraph("Aproveite os recursos premium: sem anúncios, simulados ilimitados e dashboard completo.")
                + button(config.getAppBaseUrl() + "/dashboard", "Ir para o dashboard"));
    }

    @Override
    public void sendCoinsPurchased(String to, int coins, int newBalance) {
        send(to, "Moedas adicionadas à sua conta",
            paragraph("Compra confirmada! <strong>" + coins + " moedas</strong> foram creditadas na sua conta.")
                + paragraph("Seu novo saldo é de <strong>" + newBalance + " moedas</strong>.")
                + button(config.getAppBaseUrl() + "/roleta", "Jogar agora"));
    }

    @Override
    public void sendContactReply(String to, String name, String topic, String originalMessage, String reply) {
        send(to, "Resposta ao seu contato: " + topic,
            paragraph("Olá, " + escape(name) + "!")
                + paragraph("Sobre a sua mensagem (<strong>" + escape(topic) + "</strong>), segue nossa resposta:")
                + quote(reply)
                + paragraph("Sua mensagem original:")
                + quote(originalMessage)
                + paragraph("Atenciosamente,<br>Equipe Sapiamente"));
    }

    @Override
    public void sendProgressDigest(String to, String name, String periodLabel, int completedAttempts,
                                    double averageAccuracy, long totalTimeSeconds) {
        send(to, "Seu resumo de evolução — " + periodLabel,
            paragraph("Olá, " + escape(name) + "!")
                + paragraph("Aqui está o seu resumo de estudos " + escape(periodLabel) + ":")
                + statRow("📝 Simulados concluídos", String.valueOf(completedAttempts))
                + statRow("🎯 Acerto médio", String.format("%.0f%%", averageAccuracy))
                + statRow("⏱️ Tempo estudado", formatDuration(totalTimeSeconds))
                + button(config.getAppBaseUrl() + "/dashboard", "Ver dashboard completo")
                + paragraph("Continue assim! Consistência é o que mais aproxima você da sua meta."));
    }

    /** Formata uma duração em segundos para exibição no e-mail (ex: "2h 15min", "45min", "40s"). */
    private String formatDuration(long totalSeconds) {
        if (totalSeconds <= 0) return "0min";
        long h = totalSeconds / 3600;
        long m = (totalSeconds % 3600) / 60;
        if (h > 0) return m > 0 ? h + "h " + m + "min" : h + "h";
        if (m > 0) return m + "min";
        return totalSeconds + "s";
    }

    private String statRow(String label, String value) {
        return "<p style=\"margin:0 0 10px;font-size:15px;color:#374151\">"
            + escape(label) + ": <strong>" + escape(value) + "</strong></p>";
    }

    /** Bloco de citação com quebras de linha preservadas (para mensagem original e resposta). */
    private String quote(String text) {
        String safe = escape(text).replace("\n", "<br>");
        return "<blockquote style=\"margin:0 0 16px;padding:12px 16px;border-left:3px solid #12B5EA;"
            + "background:#f5f7fa;border-radius:8px;font-size:15px;line-height:1.6;color:#374151\">"
            + safe + "</blockquote>";
    }

    private void send(String to, String subject, String body) {
        try {
            brevoApi.send(new BrevoEmailRequest(
                new BrevoEmailRequest.Sender(config.getFromName(), config.getFrom()),
                List.of(new BrevoEmailRequest.Recipient(to)),
                subject,
                wrap(subject, body)
            ));
            log.info("event=email_sent provider=brevo type=\"{}\" to={}", subject, to);
        } catch (Exception e) {
            log.error("event=email_send_failed provider=brevo type=\"{}\" to={} error={}",
                subject, to, e.getClass().getSimpleName());
        }
    }

    private String wrap(String title, String body) {
        return "<!doctype html><html><body style=\"margin:0;background:#f5f7fa;"
            + "font-family:Arial,Helvetica,sans-serif;color:#1b1f24\">"
            + "<div style=\"max-width:480px;margin:24px auto;background:#fff;border-radius:16px;"
            + "padding:32px;box-shadow:0 10px 30px rgba(15,23,42,.05)\">"
            + "<h1 style=\"font-size:20px;margin:0 0 16px\">" + escape(title) + "</h1>"
            + body
            + "</div></body></html>";
    }

    private String paragraph(String text) {
        return "<p style=\"font-size:15px;line-height:1.6;margin:0 0 16px;color:#374151\">" + text + "</p>";
    }

    private String button(String href, String label) {
        return "<p style=\"margin:0 0 16px\"><a href=\"" + escape(href) + "\" "
            + "style=\"display:inline-block;background:#12B5EA;color:#fff;text-decoration:none;"
            + "padding:12px 24px;border-radius:999px;font-weight:600\">" + escape(label) + "</a></p>";
    }

    /** Escape mínimo de HTML para valores dinâmicos interpolados no corpo. */
    private String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;");
    }
}
