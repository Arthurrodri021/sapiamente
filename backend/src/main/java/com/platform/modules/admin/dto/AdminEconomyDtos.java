package com.platform.modules.admin.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;

/** DTOs da administração de economia: planos, pacotes de moedas e concessões. */
public final class AdminEconomyDtos {

    private AdminEconomyDtos() {}

    public record PlanAdminResponse(
        String id, String name, BigDecimal price, String billingCycle, boolean active
    ) {}

    /** Campos opcionais; só os não-nulos são aplicados. */
    public record UpdatePlanRequest(
        String name, BigDecimal price, Boolean active
    ) {}

    public record CoinPackageAdminResponse(
        String id, String code, String name, int coins, int bonus,
        BigDecimal price, boolean active, int position
    ) {}

    /** Campos opcionais; só os não-nulos são aplicados. */
    public record UpdateCoinPackageRequest(
        String name, Integer coins, Integer bonus, BigDecimal price, Boolean active, Integer position
    ) {}

    /** Concede moedas (delta, pode ser negativo) e/ou define as vidas (absoluto). */
    public record GrantRequest(
        @NotBlank @Email String email, Integer coins, Integer lives
    ) {}

    public record GrantResponse(String email, int coins, int lives) {}
}
