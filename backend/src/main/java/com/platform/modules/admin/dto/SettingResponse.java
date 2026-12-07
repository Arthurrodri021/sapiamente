package com.platform.modules.admin.dto;

/** Item de configuração exposto na tela Admin → Configurações. */
public record SettingResponse(
    String key,
    String value,
    String valueType,
    String description,
    String updatedAt,
    String updatedBy
) {}
