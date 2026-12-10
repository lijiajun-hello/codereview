package com.codereview.framework.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 生成与解析。密钥和过期时间来自配置。
 */
@Component
public class JwtUtil {

    /** 用户 id 的 claim 键 */
    private static final String CLAIM_USER_ID = "userId";

    /** 登录名的 claim 键 */
    private static final String CLAIM_USERNAME = "username";

    /** 显示名的 claim 键 */
    private static final String CLAIM_NICKNAME = "nickname";

    /** 签名密钥 */
    private final SecretKey secretKey;

    /** 过期秒数 */
    private final long expireSeconds;

    /**
     * 从配置读取密钥和过期时间，密钥为空则直接失败。
     *
     * @param secret        签名密钥
     * @param expireSeconds 过期秒数
     */
    public JwtUtil(@Value("${codereview.jwt.secret:}") String secret,
                   @Value("${codereview.jwt.expire-seconds:86400}") long expireSeconds) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT secret is required, set codereview.jwt.secret or JWT_SECRET");
        }
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expireSeconds = expireSeconds;
    }

    /**
     * 生成 JWT，subject 为用户 id，用户信息作为 claim 写入。
     *
     * @param userId   用户 id
     * @param username 登录名
     * @param nickname 显示名
     * @return token 字符串
     */
    public String generateToken(Long userId, String username, String nickname) {
        Date now = new Date();
        Date expiration = new Date(now.getTime() + expireSeconds * 1000);
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim(CLAIM_USER_ID, userId)
                .claim(CLAIM_USERNAME, username)
                .claim(CLAIM_NICKNAME, nickname)
                .issuedAt(now)
                .expiration(expiration)
                .signWith(secretKey)
                .compact();
    }

    /**
     * 解析 token，返回用户身份。token 无效或过期时抛出异常。
     *
     * @param token token 字符串
     * @return 用户身份
     */
    public TokenUser parseToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        Long userId = asLong(claims.get(CLAIM_USER_ID));
        String username = asString(claims.get(CLAIM_USERNAME));
        String nickname = asString(claims.get(CLAIM_NICKNAME));
        return new TokenUser(userId, username, nickname);
    }

    /**
     * claim 值安全转长整型。
     *
     * @param value claim 原始值
     * @return 长整型，无法转换时为 null
     */
    private Long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.valueOf(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    /**
     * claim 值安全转字符串。
     *
     * @param value claim 原始值
     * @return 字符串，null 时为 null
     */
    private String asString(Object value) {
        return value == null ? null : value.toString();
    }
}
