package com.platform.shared.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca um método de controller cujo corpo de resposta deve ser cifrado com AES-GCM
 * (ver {@link PayloadEncryptionService} e {@link EncryptedResponseBodyAdvice}) antes de ir
 * para o cliente. Usado nos endpoints que entregam conteúdo de questão (Trilha, Simulado,
 * Desafios) para dificultar a extração trivial do enunciado/alternativas pela aba Network
 * do navegador.
 *
 * É ofuscação, não sigilo real — a chave de decriptação também existe no bundle JS do
 * frontend (ver `payloadEncryptionKey` em environment.ts).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface EncryptedResponse {
}
