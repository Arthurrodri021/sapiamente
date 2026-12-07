package com.platform.modules.admin.dto;

import jakarta.validation.constraints.Positive;

import java.util.List;

/** Edição dos metadados de uma prova (PUT /api/admin/provas/{provaId}). */
public record UpdateProvaMetadataRequest(
    String name,
    String examType,

    @Positive(message = "ano deve ser positivo")
    Integer year,

    @Positive(message = "dia da prova deve ser positivo")
    Integer examDay,

    @Positive(message = "duração deve ser positiva")
    Integer durationMinutes,

    List<String> tags,

    /** Prova com seleção de língua estrangeira (inglês/espanhol). NULL = mantém o valor atual. */
    Boolean hasLanguageSelection
) {}
