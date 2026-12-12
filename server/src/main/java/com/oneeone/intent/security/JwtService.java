package com.oneeone.intent.security;

import com.oneeone.intent.user.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Service
public class JwtService {
    /** HS256 要求密钥至少 256 位（32 字节），否则 jjwt 会在首次签发时才失败。 */
    static final int MIN_SECRET_BYTES = 32;

    /**
     * 历史版本公开在 application.yml 中的占位密钥。
     * 即使有人把它配进 JWT_SECRET，也必须在启动阶段拒绝，避免已泄露密钥继续签发 Token。
     */
    static final String LEGACY_PUBLIC_SECRET =
            "change-me-this-is-a-development-only-secret-key-please-rotate-123456";

    private final SecretKey key;
    private final long expirationMs;

    public JwtService(
            @Value("${app.jwt.secret:}") String secret,
            @Value("${app.jwt.expiration-ms:3600000}") long expirationMs
    ) {
        validateSecret(secret);
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
    }

    static void validateSecret(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "app.jwt.secret 未配置：请通过 JWT_SECRET 提供至少 256 位密钥；"
                            + "本地开发请显式启用 dev profile（SPRING_PROFILES_ACTIVE=dev）");
        }
        if (LEGACY_PUBLIC_SECRET.equals(secret)) {
            throw new IllegalStateException(
                    "app.jwt.secret 仍为公开的历史占位密钥，禁止用于任何环境，请立即轮换 JWT_SECRET");
        }
        int length = secret.getBytes(StandardCharsets.UTF_8).length;
        if (length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "app.jwt.secret 长度不足：HS256 要求至少 " + MIN_SECRET_BYTES
                            + " 字节（256 位），当前为 " + length + " 字节");
        }
    }

    public String generateToken(User user) {
        Date now = new Date();
        return Jwts.builder()
                .subject(user.getUsername())
                .claim("role", user.getRole().name())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMs))
                .signWith(key)
                .compact();
    }

    public String extractUsername(String token) {
        return parseClaims(token).getSubject();
    }

    public boolean isValid(String token, UserDetails user) {
        Claims claims = parseClaims(token);
        return claims.getSubject().equals(user.getUsername())
                && claims.getExpiration().after(new Date());
    }

    public long expirationMs() {
        return expirationMs;
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
