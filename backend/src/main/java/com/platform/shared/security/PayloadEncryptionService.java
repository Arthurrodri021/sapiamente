package com.platform.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Ofusca o corpo das respostas HTTP com AES-256-GCM para dificultar a extração trivial de
 * conteúdo de questão (enunciado/alternativas) pela aba Network do navegador — usado via
 * {@link EncryptedResponse}/{@link EncryptedResponseBodyAdvice} nos endpoints de Trilha,
 * Simulado e Desafios.
 *
 * IMPORTANTE: isto é ofuscação, não sigilo real. A chave de decriptação precisa existir no
 * bundle JS do frontend (`payloadEncryptionKey` em environment.ts) para o app conseguir
 * renderizar a questão — então qualquer pessoa com acesso ao bundle consegue decifrar do
 * mesmo jeito que o app faz. O objetivo é só elevar o esforço do "copiar JSON da aba
 * Network", não impedir scraping dedicado (ver REGRAS_CORRECAO/discussão do time).
 */
@Slf4j
@Service
public class PayloadEncryptionService {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;
    private static final int IV_BYTES = 12;

    private final ObjectMapper objectMapper;
    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    public PayloadEncryptionService(
        ObjectMapper objectMapper,
        @Value("${platform.security.payload-encryption-key}") String passphrase
    ) {
        this.objectMapper = objectMapper;
        this.key = deriveKey(passphrase);
    }

    private static SecretKey deriveKey(String passphrase) {
        try {
            byte[] keyBytes = MessageDigest.getInstance("SHA-256")
                .digest(passphrase.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(keyBytes, "AES");
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao derivar chave de encriptação de payload", e);
        }
    }

    public EncryptedPayload encrypt(Object body) {
        try {
            byte[] plaintext = objectMapper.writeValueAsBytes(body);
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext);

            return new EncryptedPayload(
                Base64.getEncoder().encodeToString(iv),
                Base64.getEncoder().encodeToString(ciphertext)
            );
        } catch (Exception e) {
            log.error("event=payload_encryption_failed message={}", e.getMessage(), e);
            throw new IllegalStateException("Falha ao encriptar payload de resposta", e);
        }
    }
}
