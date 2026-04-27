package com.noads.security;

import com.noads.config.NoadsProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * Mints and validates HS256 JWTs.
 *
 * MVP single-user mode (per plan §14 决策3) still uses these tokens — the
 * frontend gets one on /auth/default-login and sends it back via
 * `Authorization: Bearer ...`. Flipping `noads.security.single-user=false`
 * later will add password verification but the token plumbing stays the same.
 */
@Service
public class JwtService {

    private final SecretKey signingKey;
    private final String issuer;
    private final long ttlMillis;

    public JwtService(NoadsProperties props) {
        // jjwt 0.12.x: HS256 needs >= 32 bytes of key material. The dev secret
        // in application.yml is 60-some chars, padded above the threshold.
        byte[] keyBytes = props.getSecurity().getJwt().getSecret().getBytes(StandardCharsets.UTF_8);
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.issuer = props.getSecurity().getJwt().getIssuer();
        this.ttlMillis = props.getSecurity().getJwt().getTtlMinutes() * 60_000L;
    }

    public String mint(Long userId, String username) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(issuer)
                .subject(String.valueOf(userId))
                .claim("username", username)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(ttlMillis)))
                .signWith(signingKey)
                .compact();
    }

    /**
     * Parse + verify a token. Returns null on any failure (expired, malformed,
     * bad signature). Callers treat null as "no auth" rather than throwing.
     */
    public Claims parseOrNull(String token) {
        if (token == null || token.isBlank()) return null;
        try {
            return Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(issuer)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }
}
