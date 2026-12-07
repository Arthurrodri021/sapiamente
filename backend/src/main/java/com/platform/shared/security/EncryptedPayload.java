package com.platform.shared.security;

/**
 * Envelope de resposta cifrada com AES-GCM (ver {@link PayloadEncryptionService}). `enc`
 * identifica o formato para o interceptor do frontend saber que precisa decifrar antes de
 * repassar o JSON pro resto do app.
 */
public record EncryptedPayload(String enc, String iv, String data) {

    public EncryptedPayload(String iv, String data) {
        this("AES-GCM", iv, data);
    }
}
