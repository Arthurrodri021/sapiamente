package com.platform.modules.contact.dto;

/** Mensagem de Fale Conosco para a tela do admin (lista pendentes/respondidas com a resposta). */
public record ContactMessageResponse(
    String id,
    String name,
    String email,
    String topic,
    String message,
    String status,         // PENDING | ANSWERED
    boolean fromUser,      // true se enviada por usuário logado
    String reply,
    String repliedBy,
    String repliedAt,      // ISO-8601 ou null
    String createdAt       // ISO-8601
) {}
