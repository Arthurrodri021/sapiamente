package com.platform.modules.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Resposta do admin a uma mensagem de Fale Conosco (enviada por e-mail ao remetente). */
public record ReplyContactRequest(
    @NotBlank(message = "a resposta é obrigatória")
    @Size(max = 4000, message = "resposta muito longa (máx. 4000 caracteres)")
    String reply
) {}
