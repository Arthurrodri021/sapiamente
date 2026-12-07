package com.platform.shared.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

@Service
public class JwtService {

    @Value("${platform.jwt.secret}")
    private String secretKey;

    @Value("${platform.jwt.issuer:answer-platform}")
    private String issuer;

    @Value("${platform.jwt.audience:answer-app}")
    private String audience;

    @Value("${platform.jwt.access-token-expiration-ms}")
    private long accessTokenExpirationMs;

    @Value("${platform.jwt.refresh-token-expiration-ms}")
    private long refreshTokenExpirationMs;

    public String generateAccessToken(UserDetails userDetails) {
        return generateAccessToken(new HashMap<>(), userDetails);
    }

    /**
     * Claim que distingue o tipo do token. Sem ela, o refresh token (mesma assinatura, 24 h) era
     * aceito como access token no {@code Authorization: Bearer} — e continuava valendo depois de
     * logout/rotação/reset de senha, porque o filtro nunca consulta a tabela refresh_tokens.
     */
    public static final String CLAIM_TYPE = "typ";
    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_REFRESH = "refresh";

    public String generateAccessToken(Map<String, Object> extraClaims, UserDetails userDetails) {
        Map<String, Object> claims = new HashMap<>(extraClaims);
        claims.put(CLAIM_TYPE, TYPE_ACCESS);
        return buildToken(claims, userDetails, accessTokenExpirationMs);
    }

    public String generateRefreshToken(UserDetails userDetails) {
        Map<String, Object> claims = new HashMap<>();
        claims.put(CLAIM_TYPE, TYPE_REFRESH);
        return buildToken(claims, userDetails, refreshTokenExpirationMs);
    }

    /** Tipo do token ({@link #TYPE_ACCESS}/{@link #TYPE_REFRESH}), ou null em token legado sem a claim. */
    public String extractTokenType(String token) {
        return extractClaim(token, claims -> claims.get(CLAIM_TYPE, String.class));
    }

    /** Só tokens com typ=access autenticam requisições. Token legado (sem typ) é recusado → 401 → refresh. */
    public boolean isAccessToken(String token) {
        return TYPE_ACCESS.equals(extractTokenType(token));
    }

    public long getRefreshTokenExpirationMs() {
        return refreshTokenExpirationMs;
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        final String username = extractUsername(token);
        return username.equals(userDetails.getUsername()) && !isTokenExpired(token);
    }

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        return claimsResolver.apply(extractAllClaims(token));
    }

    private String buildToken(Map<String, Object> extraClaims, UserDetails userDetails, long expirationMs) {
        // Roles sem o prefixo ROLE_ (ex.: ROLE_ADMIN -> ADMIN). Permite ao frontend
        // conhecer os papéis após um refresh; a autorização no backend continua usando
        // as authorities carregadas do banco a cada request (JwtAuthenticationFilter).
        List<String> roles = userDetails.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .map(authority -> authority.startsWith("ROLE_") ? authority.substring(5) : authority)
            .toList();
        return Jwts.builder()
            .claims(extraClaims)
            .id(UUID.randomUUID().toString())   // jti — torna cada token único (necessário p/ hash do refresh)
            .subject(userDetails.getUsername())
            .claim("roles", roles)
            .issuer(issuer)
            .audience().add(audience).and()
            .issuedAt(new Date())
            .expiration(new Date(System.currentTimeMillis() + expirationMs))
            .signWith(getSigningKey())
            .compact();
    }

    private boolean isTokenExpired(String token) {
        return extractClaim(token, Claims::getExpiration).before(new Date());
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
            .verifyWith(getSigningKey())
            .requireIssuer(issuer)
            .requireAudience(audience)
            .build()
            .parseSignedClaims(token)
            .getPayload();
    }

    private SecretKey getSigningKey() {
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
