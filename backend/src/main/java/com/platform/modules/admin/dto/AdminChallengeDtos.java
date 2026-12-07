package com.platform.modules.admin.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** DTOs da administracao de desafios (metas/challenges). Scaffold de CRUD admin. */
public final class AdminChallengeDtos {

    private AdminChallengeDtos() {}

    /** Desafio para a tabela e o formulario de edicao (datas em 'YYYY-MM-DD'). */
    public record ChallengeResponse(
        String id,
        String code,
        String title,
        String description,
        String scope,
        String goalType,
        int goalTarget,
        String contentFilter,
        int rewardXp,
        int rewardCoins,
        LocalDate startsAt,
        LocalDate endsAt,
        boolean active,
        String createdAt,
        String updatedAt
    ) {}

    /** Criacao de desafio. O codigo e normalizado para maiusculas/sem espacos no service. */
    public record CreateChallengeRequest(
        @NotBlank @Size(min = 3, max = 60) String code,
        @NotBlank @Size(max = 140) String title,
        @Size(max = 500) String description,
        @NotBlank String scope,
        @NotBlank String goalType,
        @NotNull @Min(1) Integer goalTarget,
        @Size(max = 120) String contentFilter,
        @NotNull @Min(0) Integer rewardXp,
        @NotNull @Min(0) Integer rewardCoins,
        LocalDate startsAt,
        LocalDate endsAt,
        Boolean active
    ) {}

    /** Atualizacao (PUT / replace total). O codigo continua validado (unicidade exceto o proprio). */
    public record UpdateChallengeRequest(
        @NotBlank @Size(min = 3, max = 60) String code,
        @NotBlank @Size(max = 140) String title,
        @Size(max = 500) String description,
        @NotBlank String scope,
        @NotBlank String goalType,
        @NotNull @Min(1) Integer goalTarget,
        @Size(max = 120) String contentFilter,
        @NotNull @Min(0) Integer rewardXp,
        @NotNull @Min(0) Integer rewardCoins,
        LocalDate startsAt,
        LocalDate endsAt,
        Boolean active
    ) {}

    /** Corpo do PATCH /{id}/active (toggle da linha). */
    public record UpdateActiveRequest(
        @NotNull Boolean active
    ) {}
}
