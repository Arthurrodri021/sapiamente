package com.platform.modules.webpush;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigInteger;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;

/**
 * Criptografia do Web Push, implementada só com a JCA do JDK 21 (sem dependências externas):
 * <ul>
 *   <li><b>RFC 8291</b> — encriptação da mensagem (ECDH P-256 + HKDF-SHA256 + AES-128-GCM,
 *       content-encoding {@code aes128gcm} da RFC 8188, registro único);</li>
 *   <li><b>RFC 8292</b> — VAPID: JWT ES256 assinado com a chave privada do servidor.</li>
 * </ul>
 *
 * <p>Por que não uma biblioteca: a opção Java mais conhecida ({@code nl.martijndwars:web-push})
 * está parada desde 2021 e arrasta {@code jose4j 0.7.0} (com CVEs), {@code async-http-client}/Netty
 * e exige registrar o provider BouncyCastle. O algoritmo é pequeno e está coberto por teste de
 * ida-e-volta (encripta aqui, decripta como o navegador faria).
 *
 * <p>Formatos: chave pública = ponto não comprimido (0x04 || X || Y, 65 bytes); chave privada =
 * escalar {@code d} de 32 bytes; ambos em base64url sem padding (o mesmo do {@code web-push} do npm).
 */
public final class WebPushCrypto {

    /** Tamanho do registro (rs) anunciado no cabeçalho aes128gcm. Mensagem cabe em um registro só. */
    static final int RECORD_SIZE = 4096;
    /** Teto do payload em claro: rs − tag GCM (16) − delimitador de padding (1). */
    public static final int MAX_PAYLOAD_BYTES = RECORD_SIZE - 16 - 1;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final ECParameterSpec P256 = p256();

    private WebPushCrypto() {}

    // ── Chaves ──────────────────────────────────────────────────────────────

    public static KeyPair generateKeyPair() {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
            gen.initialize(new ECGenParameterSpec("secp256r1"), RANDOM);
            return gen.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("P-256 indisponível na JVM", e);
        }
    }

    /** Decodifica um ponto P-256 não comprimido (65 bytes) em chave pública. */
    public static ECPublicKey decodePublicKey(byte[] uncompressed) throws GeneralSecurityException {
        if (uncompressed == null || uncompressed.length != 65 || uncompressed[0] != 0x04) {
            throw new GeneralSecurityException("Chave pública P-256 inválida (esperado ponto não comprimido de 65 bytes)");
        }
        BigInteger x = new BigInteger(1, Arrays.copyOfRange(uncompressed, 1, 33));
        BigInteger y = new BigInteger(1, Arrays.copyOfRange(uncompressed, 33, 65));
        return (ECPublicKey) KeyFactory.getInstance("EC")
            .generatePublic(new ECPublicKeySpec(new ECPoint(x, y), P256));
    }

    /** Decodifica o escalar privado (32 bytes) em chave privada P-256. */
    public static ECPrivateKey decodePrivateKey(byte[] d) throws GeneralSecurityException {
        if (d == null || d.length != 32) {
            throw new GeneralSecurityException("Chave privada P-256 inválida (esperado escalar de 32 bytes)");
        }
        return (ECPrivateKey) KeyFactory.getInstance("EC")
            .generatePrivate(new ECPrivateKeySpec(new BigInteger(1, d), P256));
    }

    /** Codifica a chave pública como ponto não comprimido de 65 bytes. */
    public static byte[] encodePublicKey(ECPublicKey key) {
        byte[] out = new byte[65];
        out[0] = 0x04;
        System.arraycopy(unsigned32(key.getW().getAffineX()), 0, out, 1, 32);
        System.arraycopy(unsigned32(key.getW().getAffineY()), 0, out, 33, 32);
        return out;
    }

    /** Codifica a chave privada como escalar de 32 bytes. */
    public static byte[] encodePrivateKey(ECPrivateKey key) {
        return unsigned32(key.getS());
    }

    // ── RFC 8291: encriptação aes128gcm ────────────────────────────────────

    /**
     * Encripta o payload para a assinatura do navegador.
     *
     * @param plaintext  mensagem em claro (≤ {@link #MAX_PAYLOAD_BYTES})
     * @param uaPublic   chave {@code p256dh} da assinatura (65 bytes)
     * @param authSecret segredo {@code auth} da assinatura (16 bytes)
     * @return corpo HTTP pronto: cabeçalho (salt, rs, keyid) + ciphertext
     */
    public static byte[] encrypt(byte[] plaintext, byte[] uaPublic, byte[] authSecret) throws GeneralSecurityException {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return encrypt(plaintext, uaPublic, authSecret, generateKeyPair(), salt);
    }

    /** Variante determinística (chave efêmera e salt fornecidos) — usada nos testes. */
    static byte[] encrypt(byte[] plaintext, byte[] uaPublic, byte[] authSecret,
                          KeyPair ephemeral, byte[] salt) throws GeneralSecurityException {
        if (plaintext.length > MAX_PAYLOAD_BYTES) {
            throw new GeneralSecurityException("Payload grande demais para Web Push: " + plaintext.length + " bytes");
        }
        if (authSecret == null || authSecret.length != 16) {
            throw new GeneralSecurityException("Segredo auth inválido (esperado 16 bytes)");
        }
        ECPublicKey uaKey = decodePublicKey(uaPublic);
        byte[] asPublic = encodePublicKey((ECPublicKey) ephemeral.getPublic());

        byte[] ecdhSecret = ecdh((ECPrivateKey) ephemeral.getPrivate(), uaKey);
        byte[][] keys = deriveKeys(ecdhSecret, authSecret, uaPublic, asPublic, salt);

        // Registro único e último: payload || 0x02 (delimitador, sem padding extra).
        byte[] padded = Arrays.copyOf(plaintext, plaintext.length + 1);
        padded[plaintext.length] = 0x02;

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keys[0], "AES"), new GCMParameterSpec(128, keys[1]));
        byte[] ciphertext = cipher.doFinal(padded);

        ByteBuffer body = ByteBuffer.allocate(16 + 4 + 1 + asPublic.length + ciphertext.length);
        body.put(salt).putInt(RECORD_SIZE).put((byte) asPublic.length).put(asPublic).put(ciphertext);
        return body.array();
    }

    /**
     * Deriva {CEK (16 bytes), NONCE (12 bytes)} conforme RFC 8291 §3.4 / RFC 8188 §2.2.
     * Exposto ao pacote para o teste decriptar como o navegador.
     */
    static byte[][] deriveKeys(byte[] ecdhSecret, byte[] authSecret, byte[] uaPublic, byte[] asPublic, byte[] salt)
            throws GeneralSecurityException {
        // PRK_key = HMAC(auth_secret, ecdh_secret); IKM = HKDF-Expand(PRK_key, key_info, 32)
        byte[] prkKey = hmac(authSecret, ecdhSecret);
        byte[] keyInfo = concat("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), uaPublic, asPublic, new byte[]{1});
        byte[] ikm = hmac(prkKey, keyInfo);

        // PRK = HMAC(salt, IKM); CEK/NONCE = HKDF-Expand(PRK, info, L)
        byte[] prk = hmac(salt, ikm);
        byte[] cek = Arrays.copyOf(hmac(prk, concat("Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), new byte[]{1})), 16);
        byte[] nonce = Arrays.copyOf(hmac(prk, concat("Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), new byte[]{1})), 12);
        return new byte[][]{cek, nonce};
    }

    static byte[] ecdh(ECPrivateKey privateKey, ECPublicKey publicKey) throws GeneralSecurityException {
        KeyAgreement ka = KeyAgreement.getInstance("ECDH");
        ka.init(privateKey);
        ka.doPhase(publicKey, true);
        return ka.generateSecret();
    }

    // ── RFC 8292: VAPID ────────────────────────────────────────────────────

    /**
     * Monta o JWT VAPID (ES256) para o push service do endpoint.
     *
     * @param audience origem do endpoint ({@link #audienceOf(String)})
     * @param subject  contato (mailto:/https:)
     * @param expEpochSeconds expiração (máx. 24h à frente, pela RFC)
     */
    public static String vapidJwt(String audience, String subject, long expEpochSeconds, ECPrivateKey key)
            throws GeneralSecurityException {
        String header = b64url("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8));
        String claims = b64url(("{\"aud\":\"" + jsonEscape(audience) + "\",\"exp\":" + expEpochSeconds
            + ",\"sub\":\"" + jsonEscape(subject) + "\"}").getBytes(StandardCharsets.UTF_8));
        String signingInput = header + "." + claims;

        // JWS ES256 exige assinatura "crua" r||s (64 bytes), não DER — o JDK entrega direto no formato P1363.
        Signature signer = Signature.getInstance("SHA256withECDSAinP1363Format");
        signer.initSign(key);
        signer.update(signingInput.getBytes(StandardCharsets.US_ASCII));
        return signingInput + "." + b64url(signer.sign());
    }

    /** Origem (scheme://host[:porta]) do endpoint — o "aud" do VAPID. */
    public static String audienceOf(String endpoint) {
        URI uri = URI.create(endpoint);
        String origin = uri.getScheme() + "://" + uri.getHost();
        return uri.getPort() == -1 ? origin : origin + ":" + uri.getPort();
    }

    // ── util ───────────────────────────────────────────────────────────────

    public static String b64url(byte[] data) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }

    /** Decodifica base64url com ou sem padding (aceita também base64 padrão com +/). */
    public static byte[] b64urlDecode(String value) {
        String normalized = value.trim().replace('+', '-').replace('/', '_').replace("=", "");
        return Base64.getUrlDecoder().decode(normalized);
    }

    static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] concat(byte[]... parts) {
        int len = 0;
        for (byte[] p : parts) len += p.length;
        byte[] out = new byte[len];
        int pos = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, pos, p.length);
            pos += p.length;
        }
        return out;
    }

    private static byte[] unsigned32(BigInteger value) {
        byte[] raw = value.toByteArray();
        if (raw.length == 32) return raw;
        byte[] out = new byte[32];
        if (raw.length > 32) {
            System.arraycopy(raw, raw.length - 32, out, 0, 32);  // remove o byte de sinal
        } else {
            System.arraycopy(raw, 0, out, 32 - raw.length, raw.length);  // completa com zeros à esquerda
        }
        return out;
    }

    private static String jsonEscape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static ECParameterSpec p256() {
        try {
            AlgorithmParameters params = AlgorithmParameters.getInstance("EC");
            params.init(new ECGenParameterSpec("secp256r1"));
            return params.getParameterSpec(ECParameterSpec.class);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("P-256 indisponível na JVM", e);
        }
    }
}
