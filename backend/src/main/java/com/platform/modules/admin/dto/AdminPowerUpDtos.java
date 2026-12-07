package com.platform.modules.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** DTOs da administração do catálogo de power-ups (somente ADMIN). */
public final class AdminPowerUpDtos {

    private AdminPowerUpDtos() {}

    public record PowerUpResponse(
        String code,
        String name,
        String description,
        String icon,
        String rarity,
        int weight,
        boolean freeOnly,
        boolean active,
        int position
    ) {}

    /** Corpo de criação. O {@code code} é a chave (imutável após criado). */
    public record CreatePowerUpRequest(
        @NotBlank @Size(max = 60) String code,
        @NotBlank @Size(max = 120) String name,
        @Size(max = 400) String description,
        @Size(max = 60) String icon,
        String rarity,
        @Min(0) @Max(100000) int weight,
        Boolean freeOnly,
        Boolean active,
        int position
    ) {}

    /** Corpo de edição (o code vem no path). */
    public record UpdatePowerUpRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 400) String description,
        @Size(max = 60) String icon,
        String rarity,
        @Min(0) @Max(100000) int weight,
        Boolean freeOnly,
        Boolean active,
        int position
    ) {}

    public record UpdateActiveRequest(boolean active) {}
}
