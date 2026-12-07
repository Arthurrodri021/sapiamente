package com.platform.modules.admin.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Atualização de status de uma prova: publicar / rascunho / agendar (handoff-admin.md §5). */
public record UpdateProvaStatusRequest(
    @NotNull
    @Pattern(regexp = "DRAFT|PUBLISHED|SCHEDULED", message = "status deve ser DRAFT, PUBLISHED ou SCHEDULED")
    String status
) {}
