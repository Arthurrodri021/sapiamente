package com.platform.modules.admin.dto;

import jakarta.validation.constraints.NotBlank;

/** Atualização de um parâmetro de configuração. */
public record UpdateSettingRequest(
    @NotBlank String key,
    @NotBlank String value
) {}
