package com.platform.shared.payment.asaas;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/**
 * Ativa a integração Asaas apenas quando platform.asaas.api-key está preenchida.
 * Sem a chave (test, dev sem .env), o MockPaymentProvider continua sendo o bean usado.
 */
public class AsaasEnabledCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return StringUtils.hasText(context.getEnvironment().getProperty("platform.asaas.api-key"));
    }
}
