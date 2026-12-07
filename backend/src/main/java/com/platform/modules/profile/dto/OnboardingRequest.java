package com.platform.modules.profile.dto;

import jakarta.validation.constraints.Size;

/**
 * Coleta de perfil pós-cadastro: área preferida (LINGUAGENS|HUMANAS|EXATAS, ou vazio) e
 * tipo de prova preferido (ENEM, FUVEST...). Ambos opcionais — salvar marca o onboarding como feito.
 */
public record OnboardingRequest(
    @Size(max = 20) String preferredArea,
    @Size(max = 50) String preferredExamType
) {}
