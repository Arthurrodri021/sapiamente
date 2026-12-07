package com.platform.shared.email.brevo.dto;

import java.util.List;

/**
 * Payload do endpoint transacional do Brevo (POST /v3/smtp/email).
 * Apenas os campos que usamos.
 */
public record BrevoEmailRequest(
    Sender sender,
    List<Recipient> to,
    String subject,
    String htmlContent
) {
    public record Sender(String name, String email) {}
    public record Recipient(String email) {}
}
