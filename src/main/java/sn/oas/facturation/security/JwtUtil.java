package sn.oas.facturation.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SecurityException;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

@Slf4j
@Component
public class JwtUtil {
    @Value("${app.jwt.secret}")
    private String jwtSecret;
    @Value("${app.jwt.expiration}")
    private long jwtExpirationMs;
    @Value("${app.jwt.refresh-expiration}")
    private long jwtRefreshExpirationMs;
    private SecretKey key;
    // Initializes the key after the class is instantiated and the jwtSecret is injected,
    // preventing the repeated creation of the key and enhancing performance
    @PostConstruct
    public void init() {
        this.key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }
    // Generate JWT Access token (6 hours)
    public String generateToken(String username) {
        return Jwts.builder()
                .subject(username)
                .claim("token_type", "access")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + jwtExpirationMs))
                .signWith(key)
                .compact();
    }
    // Generate one identified refresh token in a revocable family.
    public String generateRefreshToken(String username, String tokenId, String familyId) {
        return Jwts.builder()
                .subject(username)
                .id(tokenId)
                .claim("family_id", familyId)
                .claim("token_type", "refresh")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + jwtRefreshExpirationMs))
                .signWith(key)
                .compact();
    }

    public String generateProformaEmailActionToken(Long proformaId, Long clientId, String email,
                                                    String action, long issuedAtMillis) {
        long expirationMillis = issuedAtMillis + 7L * 24 * 60 * 60 * 1000;
        return Jwts.builder()
                .subject(email)
                .claim("token_type", "proforma_email_action")
                .claim("proforma_id", proformaId)
                .claim("client_id", clientId)
                .claim("action", action)
                .claim("issued_at_ms", Long.toString(issuedAtMillis))
                .id(UUID.randomUUID().toString())
                .issuedAt(new Date(issuedAtMillis))
                .expiration(new Date(expirationMillis))
                .signWith(key)
                .compact();
    }

    public Claims parseProformaEmailActionToken(String token) {
        Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        if (!"proforma_email_action".equals(claims.get("token_type", String.class))) {
            throw new IllegalArgumentException("Invalid proforma email action token type");
        }
        return claims;
    }
    // Get username from JWT token
    public String getUsernameFromToken(String token) {
        return Jwts.parser()
                .verifyWith(key).build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();
    }
    // Validate JWT token
    public boolean validateJwtToken(String token) {
        try {
            Jwts.parser().verifyWith(key).build().parseSignedClaims(token);
            return true;
        } catch (SecurityException e) {
            log.warn("Invalid JWT signature: {}", e.getMessage());
        } catch (MalformedJwtException e) {
            log.warn("Invalid JWT token: {}", e.getMessage());
        } catch (ExpiredJwtException e) {
            log.warn("JWT token is expired: {}", e.getMessage());
        } catch (UnsupportedJwtException e) {
            log.warn("JWT token is unsupported: {}", e.getMessage());
        } catch (IllegalArgumentException e) {
            log.warn("JWT claims string is empty: {}", e.getMessage());
        }
        return false;
    }

    /** Access tokens must never be interchangeable with refresh tokens. */
    public boolean isAccessToken(String token) {
        return validateJwtToken(token) && "access".equals(getTokenType(token));
    }

    /** Only refresh tokens issued with rotation metadata can be renewed. */
    public boolean isRefreshToken(String token) {
        if (!validateJwtToken(token)) return false;
        Claims claims = getClaims(token);
        return "refresh".equals(claims.get("token_type", String.class))
                && claims.getId() != null
                && claims.get("family_id", String.class) != null;
    }

    public String getRefreshTokenId(String token) {
        return getClaims(token).getId();
    }

    public String getRefreshTokenFamilyId(String token) {
        return getClaims(token).get("family_id", String.class);
    }

    private Claims getClaims(String token) {
        return Jwts.parser().verifyWith(key).build()
                .parseSignedClaims(token).getPayload();
    }

    private String getTokenType(String token) {
        return Jwts.parser().verifyWith(key).build()
                .parseSignedClaims(token).getPayload().get("token_type", String.class);
    }
}
