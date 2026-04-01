package com.privacychat.security;

import com.privacychat.config.AppProperties;
import com.privacychat.model.UserDoc;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final SecretKey secretKey;
    private final long expirationMs;

    public JwtService(AppProperties properties) {
        this.secretKey = buildKey(properties.jwt().secret());
        this.expirationMs = properties.jwt().expirationMs();
    }

    public String generateToken(UserDoc user) {
        Instant now = Instant.now();
        return Jwts.builder()
            .subject(user.getId())
            .claim("userId", user.getId())
            .claim("username", user.getUsername())
            .claim("role", user.getRole().name())
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plusMillis(expirationMs)))
            .signWith(secretKey)
            .compact();
    }

    public Optional<String> extractUserId(String token) {
        try {
            return Optional.ofNullable(parseClaims(token).get("userId", String.class));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public Optional<String> extractRole(String token) {
        try {
            return Optional.ofNullable(parseClaims(token).get("role", String.class));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public Optional<String> extractUsername(String token) {
        try {
            return Optional.ofNullable(parseClaims(token).get("username", String.class));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public boolean isValid(String token) {
        try {
            parseClaims(token);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
            .verifyWith(secretKey)
            .build()
            .parseSignedClaims(token)
            .getPayload();
    }

    private SecretKey buildKey(String secret) {
        byte[] keyBytes;
        if (secret == null) {
            keyBytes = "privacy-chat-secret-change-me".getBytes(StandardCharsets.UTF_8);
        } else if (secret.length() >= 32 && looksBase64(secret)) {
            keyBytes = Decoders.BASE64.decode(secret);
        } else {
            keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        }
        if (keyBytes.length < 32) {
            keyBytes = sha256(keyBytes);
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    private boolean looksBase64(String value) {
        return value.matches("^[A-Za-z0-9+/=]+$");
    }

    private byte[] sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return digest.digest(bytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }
}
