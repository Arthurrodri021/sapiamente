package com.platform.modules.contact.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Envio público de mensagem de Fale Conosco (POST /api/contact). */
public record ContactRequest(
    @NotBlank(message = "nome é obrigatório")
    @Size(max = 120, message = "nome muito longo")
    String name,

    @NotBlank(message = "e-mail é obrigatório")
    @Email(message = "e-mail inválido")
    @Size(max = 255, message = "e-mail muito longo")
    String email,

    @NotBlank(message = "tema é obrigatório")
    @Size(max = 60, message = "tema inválido")
    String topic,

    @NotBlank(message = "mensagem é obrigatória")
    @Size(max = 4000, message = "mensagem muito longa (máx. 4000 caracteres)")
    String message
) {}
