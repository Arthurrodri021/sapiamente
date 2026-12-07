package com.platform.shared.email;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Implementação mock de EmailProvider para ambientes dev/test.
 * Apenas loga o que seria enviado — nenhum e-mail real é disparado.
 * Substituir por BrevoEmailProvider em produção.
 */
@Slf4j
@Component
@Profile({"dev", "test", "default"})
public class MockEmailProvider implements EmailProvider {

    @Override
    public void sendPasswordReset(String to, String token) {
        log.info("event=email_mock type=password_reset to={} reset_link=http://localhost:4200/auth/reset-password?token={}", to, token);
    }

    @Override
    public void sendEmailConfirmation(String to, String token) {
        log.info("event=email_mock type=email_confirmation to={} confirm_link=http://localhost:4200/auth/confirm-email?token={}", to, token);
    }

    @Override
    public void sendWelcome(String to, String name) {
        log.info("event=email_mock type=welcome to={} name={}", to, name);
    }

    @Override
    public void sendPasswordChanged(String to) {
        log.info("event=email_mock type=password_changed to={}", to);
    }

    @Override
    public void sendLoginAlert(String to, String ipAddress) {
        log.info("event=email_mock type=login_alert to={} ip={}", to, ipAddress);
    }

    @Override
    public void sendEmailChangeVerification(String newEmail, String token) {
        log.info("event=email_mock type=email_change_verification to={} confirm_link=http://localhost:4200/auth/confirm-email-change?token={}", newEmail, token);
    }

    @Override
    public void sendEmailChangeNotification(String oldEmail, String newEmail) {
        log.info("event=email_mock type=email_change_notification to={} new_email={}", oldEmail, newEmail);
    }

    @Override
    public void sendSubscriptionActivated(String to, String planName) {
        log.info("event=email_mock type=subscription_activated to={} plan={}", to, planName);
    }

    @Override
    public void sendCoinsPurchased(String to, int coins, int newBalance) {
        log.info("event=email_mock type=coins_purchased to={} coins={} balance={}", to, coins, newBalance);
    }

    @Override
    public void sendContactReply(String to, String name, String topic, String originalMessage, String reply) {
        log.info("event=email_mock type=contact_reply to={} topic=\"{}\"", to, topic);
    }

    @Override
    public void sendProgressDigest(String to, String name, String periodLabel, int completedAttempts,
                                    double averageAccuracy, long totalTimeSeconds) {
        log.info("event=email_mock type=progress_digest to={} period=\"{}\" attempts={} accuracy={} time_seconds={}",
            to, periodLabel, completedAttempts, averageAccuracy, totalTimeSeconds);
    }
}
