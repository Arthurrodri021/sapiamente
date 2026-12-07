package com.platform.modules.webpush;

import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.util.Arrays;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebPushCryptoTest {

    /** Encripta como o servidor e decripta como o navegador faria (RFC 8291) — prova o formato aes128gcm. */
    @Test
    void encrypt_roundTripDecryptsLikeTheBrowser() throws Exception {
        KeyPair ua = WebPushCrypto.generateKeyPair();               // chaves do navegador
        byte[] uaPublic = WebPushCrypto.encodePublicKey((ECPublicKey) ua.getPublic());
        byte[] auth = new byte[16];
        new SecureRandom().nextBytes(auth);
        byte[] message = "{\"title\":\"Olá ❤️\",\"url\":\"/trilha\"}".getBytes(StandardCharsets.UTF_8);

        byte[] body = WebPushCrypto.encrypt(message, uaPublic, auth);

        // Cabeçalho aes128gcm: salt(16) | rs(4) | idlen(1) | keyid(as_public)
        ByteBuffer buf = ByteBuffer.wrap(body);
        byte[] salt = new byte[16];
        buf.get(salt);
        assertThat(buf.getInt()).isEqualTo(WebPushCrypto.RECORD_SIZE);
        int idLen = buf.get();
        assertThat(idLen).isEqualTo(65);
        byte[] asPublic = new byte[idLen];
        buf.get(asPublic);
        byte[] ciphertext = new byte[buf.remaining()];
        buf.get(ciphertext);

        byte[] ecdh = WebPushCrypto.ecdh((ECPrivateKey) ua.getPrivate(), WebPushCrypto.decodePublicKey(asPublic));
        byte[][] keys = WebPushCrypto.deriveKeys(ecdh, auth, uaPublic, asPublic, salt);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keys[0], "AES"), new GCMParameterSpec(128, keys[1]));
        byte[] padded = cipher.doFinal(ciphertext);

        assertThat(padded[padded.length - 1]).isEqualTo((byte) 0x02);  // delimitador do último registro
        assertThat(Arrays.copyOf(padded, padded.length - 1)).isEqualTo(message);
    }

    /** Vetor de teste oficial da RFC 8291, Apêndice A — garante compatibilidade com os navegadores. */
    @Test
    void encrypt_matchesRfc8291TestVector() throws Exception {
        byte[] plaintext = "When I grow up, I want to be a watermelon".getBytes(StandardCharsets.US_ASCII);
        KeyPair asKeys = new KeyPair(
            WebPushCrypto.decodePublicKey(WebPushCrypto.b64urlDecode(
                "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8")),
            WebPushCrypto.decodePrivateKey(WebPushCrypto.b64urlDecode("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw")));
        byte[] uaPublic = WebPushCrypto.b64urlDecode(
            "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4");
        byte[] auth = WebPushCrypto.b64urlDecode("BTBZMqHH6r4Tts7J_aSIgg");
        byte[] salt = WebPushCrypto.b64urlDecode("DGv6ra1nlYgDCS1FRnbzlw");

        byte[] body = WebPushCrypto.encrypt(plaintext, uaPublic, auth, asKeys, salt);

        assertThat(WebPushCrypto.b64url(body)).isEqualTo(
            "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_"
                + "yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN");
    }

    @Test
    void encrypt_rejectsOversizedPayloadAndBadAuth() {
        KeyPair ua = WebPushCrypto.generateKeyPair();
        byte[] uaPublic = WebPushCrypto.encodePublicKey((ECPublicKey) ua.getPublic());

        assertThatThrownBy(() -> WebPushCrypto.encrypt(new byte[WebPushCrypto.MAX_PAYLOAD_BYTES + 1], uaPublic, new byte[16]))
            .hasMessageContaining("grande demais");
        assertThatThrownBy(() -> WebPushCrypto.encrypt(new byte[10], uaPublic, new byte[8]))
            .hasMessageContaining("auth");
    }

    @Test
    void vapidJwt_isVerifiableWithThePublicKey() throws Exception {
        KeyPair vapid = WebPushCrypto.generateKeyPair();

        String jwt = WebPushCrypto.vapidJwt("https://fcm.googleapis.com", "mailto:contato@sapiamente.com",
            1_900_000_000L, (ECPrivateKey) vapid.getPrivate());

        String[] parts = jwt.split(Pattern.quote("."));
        assertThat(parts).hasSize(3);
        String claims = new String(WebPushCrypto.b64urlDecode(parts[1]), StandardCharsets.UTF_8);
        assertThat(claims).contains("\"aud\":\"https://fcm.googleapis.com\"")
            .contains("\"exp\":1900000000").contains("\"sub\":\"mailto:contato@sapiamente.com\"");

        Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
        verifier.initVerify(vapid.getPublic());
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(verifier.verify(WebPushCrypto.b64urlDecode(parts[2]))).isTrue();
    }

    @Test
    void keys_roundTripThroughBase64url() throws Exception {
        KeyPair pair = WebPushCrypto.generateKeyPair();
        String pub = WebPushCrypto.b64url(WebPushCrypto.encodePublicKey((ECPublicKey) pair.getPublic()));
        String priv = WebPushCrypto.b64url(WebPushCrypto.encodePrivateKey((ECPrivateKey) pair.getPrivate()));

        assertThat(WebPushCrypto.decodePublicKey(WebPushCrypto.b64urlDecode(pub)).getW())
            .isEqualTo(((ECPublicKey) pair.getPublic()).getW());
        assertThat(WebPushCrypto.decodePrivateKey(WebPushCrypto.b64urlDecode(priv)).getS())
            .isEqualTo(((ECPrivateKey) pair.getPrivate()).getS());
    }

    @Test
    void audienceOf_keepsOnlyTheOrigin() {
        assertThat(WebPushCrypto.audienceOf("https://fcm.googleapis.com/fcm/send/abc:123"))
            .isEqualTo("https://fcm.googleapis.com");
        assertThat(WebPushCrypto.audienceOf("https://push.example.com:8443/x"))
            .isEqualTo("https://push.example.com:8443");
    }
}
