package com.platform.modules.contact;

import java.util.List;

/** Temas (assuntos) disponíveis no formulário público de Fale Conosco. Fonte única de verdade. */
public final class ContactTopics {

    private ContactTopics() {}

    public static final List<String> ALL = List.of(
        "Dúvida geral",
        "Sugestão/Feedback",
        "Problema técnico (bug)",
        "Financeiro/Assinatura",
        "Reportar conteúdo/questão",
        "Parceria/Comercial",
        "Outro"
    );

    public static boolean isValid(String topic) {
        return topic != null && ALL.contains(topic.trim());
    }
}
