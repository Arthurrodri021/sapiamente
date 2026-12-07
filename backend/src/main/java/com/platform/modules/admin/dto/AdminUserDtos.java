package com.platform.modules.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** DTOs da administração de usuários: listagem e alteração manual de plano. */
public final class AdminUserDtos {

    private AdminUserDtos() {}

    /**
     * Linha da tabela de usuários no painel admin.
     * - {@code plan}: id real do plano da assinatura mais recente ({@code free | premium-monthly | premium-annual}).
     * - {@code status}: canônico ({@code ACTIVE | PENDING | INACTIVE | CANCELLED}).
     * - {@code lastPaymentDate}/{@code lastPaymentValue}: nulos quando o usuário nunca assinou um plano pago.
     * - {@code planExpiresAt}: data de expiração da assinatura vigente; nulo quando free ou sem expiração
     *   (ex.: plano concedido manualmente pelo admin).
     */
    public record UserAdminResponse(
        String id,
        String name,
        String email,
        String plan,
        String status,
        LocalDate lastPaymentDate,
        BigDecimal lastPaymentValue,
        LocalDate planExpiresAt,
        /** Plataforma do acesso mais recente ({@code APP | WEB_MOBILE | WEB_DESKTOP}); nulo se nunca registrado. */
        String lastPlatform,
        java.time.Instant lastPlatformAt,
        /** Todas as plataformas já usadas, da mais recente para a mais antiga. */
        java.util.List<String> platforms,
        /** Data/hora do cadastro do usuário. */
        java.time.Instant createdAt,
        /** Origem do cadastro (divulgação): utm_source/medium/campaign e domínio de referência; nulos = direto. */
        String signupSource,
        String signupMedium,
        String signupCampaign,
        String signupReferrer
    ) {}

    /**
     * Alteração manual de plano — NÃO dispara cobrança; o motivo é obrigatório (auditoria).
     * {@code plan} é o id real ({@code free | premium-monthly | premium-annual}).
     * {@code expiresAt} (opcional, só para planos pagos) define a expiração da cortesia;
     * nulo => acesso sem expiração.
     */
    public record ChangePlanRequest(
        @NotBlank String plan,
        @NotBlank @Size(min = 5, message = "Motivo deve ter ao menos 5 caracteres") String reason,
        LocalDate expiresAt
    ) {}

    /**
     * Alteração do status da conta. {@code status} aceita apenas {@code ACTIVE | INACTIVE}
     * ({@code INACTIVE} suspende a conta e bloqueia o login). Pendente/Cancelado derivam da
     * assinatura e não são definidos por aqui. {@code reason} é opcional (auditoria).
     */
    public record ChangeStatusRequest(
        @NotBlank String status,
        String reason
    ) {}
}
