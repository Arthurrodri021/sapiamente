package com.platform.shared.email.brevo;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/**
 * Ativa o BrevoEmailProvider apenas quando platform.email.brevo-api-key está preenchida.
 * Sem a chave (test, dev sem .env), o MockEmailProvider continua sendo o bean usado.
 * Com a chave (dev OU prod), o Brevo assume — envio real de e-mails.
 */
public class BrevoEnabledCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return StringUtils.hasText(context.getEnvironment().getProperty("platform.email.brevo-api-key"));
    }
}
