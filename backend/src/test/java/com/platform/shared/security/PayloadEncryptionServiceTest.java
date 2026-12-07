package com.platform.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PayloadEncryptionServiceTest {

    private static final String PASSPHRASE = "test-payload-key";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final PayloadEncryptionService service = new PayloadEncryptionService(objectMapper, PASSPHRASE);

    @Test
    void encrypt_producesEnvelopeThatDecryptsBackToTheOriginalJson() throws Exception {
        Map<String, Object> body = Map.of("statement", "Qual o valor de x?", "answer", "A");

        EncryptedPayload envelope = service.encrypt(body);

        assertThat(envelope.enc()).isEqualTo("AES-GCM");
        assertThat(envelope.iv()).isNotBlank();
        assertThat(envelope.data()).isNotBlank();

        String decrypted = decryptWithSamePassphrase(envelope);
        Map<String, Object> roundTripped = objectMapper.readValue(decrypted, new com.fasterxml.jackson.core.type.TypeReference<>() {});
        assertThat(roundTripped).containsEntry("statement", "Qual o valor de x?").containsEntry("answer", "A");
    }

    @Test
    void encrypt_neverReturnsThePlaintextAsSubstring() {
        EncryptedPayload envelope = service.encrypt(Map.of("statement", "SENHA_SECRETA_DA_QUESTAO"));

        assertThat(envelope.data()).doesNotContain("SENHA_SECRETA_DA_QUESTAO");
    }

    @Test
    void encrypt_usesARandomIvEachCall_soCiphertextNeverRepeatsForTheSamePayload() {
        Map<String, Object> body = Map.of("statement", "mesma questao");

        EncryptedPayload first = service.encrypt(body);
        EncryptedPayload second = service.encrypt(body);

        assertThat(first.iv()).isNotEqualTo(second.iv());
        assertThat(first.data()).isNotEqualTo(second.data());
    }

    @Test
    void wrongPassphrase_failsToDecrypt() {
        EncryptedPayload envelope = service.encrypt(Map.of("statement", "x"));

        org.junit.jupiter.api.Assertions.assertThrows(Exception.class,
            () -> decryptWith(envelope, "chave-errada"));
    }

    /** Replica a derivação de chave do serviço para confirmar que o envelope é decifrável de fora. */
    private static String decryptWithSamePassphrase(EncryptedPayload envelope) throws Exception {
        return decryptWith(envelope, PASSPHRASE);
    }

    private static String decryptWith(EncryptedPayload envelope, String passphrase) throws Exception {
        byte[] keyBytes = MessageDigest.getInstance("SHA-256").digest(passphrase.getBytes(StandardCharsets.UTF_8));
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes, "AES"),
            new GCMParameterSpec(128, Base64.getDecoder().decode(envelope.iv())));
        byte[] plaintext = cipher.doFinal(Base64.getDecoder().decode(envelope.data()));
        return new String(plaintext, StandardCharsets.UTF_8);
    }
}
