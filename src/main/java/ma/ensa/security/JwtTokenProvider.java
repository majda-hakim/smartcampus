package ma.ensa.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Date;

/**
 * Génération et validation des JWT (HMAC-SHA256).
 *
 * Configuration :
 *   app.jwt.secret        (ou variable d'environnement JWT_SECRET) : au moins 32 caractères
 *   app.jwt.expiration-ms (ou JWT_EXPIRATION_MS) : 24 h par défaut
 *
 * Si aucun secret n'est fourni, une clé aléatoire est générée au démarrage :
 * pratique en développement, mais les tokens deviennent invalides à chaque
 * redémarrage et ne sont pas partagés entre plusieurs réplicas.
 */
@Component
@Slf4j
public class JwtTokenProvider {

    private static final int MIN_SECRET_BYTES = 32; // 256 bits pour HS256
    private static final String ISSUER = "smartcampus";

    @Value("${app.jwt.secret:${JWT_SECRET:}}")
    private String jwtSecret;

    @Value("${app.jwt.expiration-ms:${JWT_EXPIRATION_MS:86400000}}")
    private long jwtExpirationMs;

    @Value("${app.jwt.allow-generated-secret:true}")
    private boolean allowGeneratedSecret;

    private SecretKey signingKey;

    @PostConstruct
    void init() {
        if (!StringUtils.hasText(jwtSecret)) {
            if (!allowGeneratedSecret) {
                throw new IllegalStateException("JWT_SECRET doit être configuré dans cet environnement");
            }
            byte[] random = new byte[64];
            new SecureRandom().nextBytes(random);
            signingKey = Keys.hmacShaKeyFor(random);
            log.warn("Aucun secret JWT configuré (app.jwt.secret / JWT_SECRET) : "
                    + "clé aléatoire générée. Les tokens seront invalidés au redémarrage. "
                    + "Configurez JWT_SECRET en production.");
            return;
        }
        byte[] keyBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "app.jwt.secret doit contenir au moins " + MIN_SECRET_BYTES + " octets");
        }
        signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateToken(Long userId, String email, String role) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + jwtExpirationMs);

        return Jwts.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(userId))
                .claim("email", email)
                .claim("role", role)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    public long getExpirationMs() {
        return jwtExpirationMs;
    }

    public Long extractUserId(String token) {
        return Long.parseLong(parseClaims(token).getSubject());
    }

    /** Vérifie la signature, l'émetteur et la date d'expiration. */
    public boolean validateToken(String token) {
        try {
            parseClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("JWT invalide : {}", e.getMessage());
            return false;
        }
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(ISSUER)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
