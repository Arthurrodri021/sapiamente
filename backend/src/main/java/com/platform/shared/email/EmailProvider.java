package com.platform.shared.email;

/**
 * Abstração para envio de e-mails transacionais.
 * Implementação de produção usará Brevo via API REST.
 */
public interface EmailProvider {

    void sendPasswordReset(String to, String token);

    void sendEmailConfirmation(String to, String token);

    void sendWelcome(String to, String name);

    void sendPasswordChanged(String to);

    void sendLoginAlert(String to, String ipAddress);

    void sendEmailChangeVerification(String newEmail, String token);

    void sendEmailChangeNotification(String oldEmail, String newEmail);

    void sendSubscriptionActivated(String to, String planName);

    void sendCoinsPurchased(String to, int coins, int newBalance);

    /** Resposta do admin a uma mensagem de Fale Conosco enviada ao remetente. */
    void sendContactReply(String to, String name, String topic, String originalMessage, String reply);

    /**
     * E-mail periódico de evolução (réplica resumida do dashboard): quantos simulados o aluno
     * concluiu, % média de acerto e tempo total estudado no período (semana ou mês).
     */
    void sendProgressDigest(String to, String name, String periodLabel, int completedAttempts,
                             double averageAccuracy, long totalTimeSeconds);
}
