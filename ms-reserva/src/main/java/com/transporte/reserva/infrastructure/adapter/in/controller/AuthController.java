package com.transporte.reserva.infrastructure.adapter.in.controller;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * Controlador de autenticación - Genera tokens JWT para testing.
 *
 * IMPORTANTE: Este endpoint es SOLO para desarrollo/testing.
 * En producción, los tokens deben venir de un IdP (Keycloak, Auth0, etc.)
 *
 * Formato del token (compatible con Keycloak):
 * {
 *   "sub": "username",
 *   "preferred_username": "username",
 *   "realm_access": { "roles": ["ROLE_USER"] },
 *   "exp": ...,
 *   "iat": ...
 * }
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    @Value("${app.security.jwt.secret:transporte-super-secret-key-for-hmac-sha256-must-be-long-enough}")
    private String jwtSecret;

    /**
     * Genera un token JWT con los roles especificados.
     *
     * @param request { "username": "admin", "roles": ["ROLE_ADMIN"] }
     * @return Token JWT firmado con HS256
     */
    @PostMapping("/token")
    public Map<String, Object> generateToken(@RequestBody TokenRequest request) {
        String username = request.username() != null ? request.username() : "user";
        List<String> roles = request.roles() != null ? request.roles() : List.of("ROLE_USER");

        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));

        Instant now = Instant.now();
        Instant expiration = now.plus(24, ChronoUnit.HOURS);

        String token = Jwts.builder()
            .subject(username)
            .claim("preferred_username", username)
            .claim("realm_access", Map.of("roles", roles))
            .issuedAt(Date.from(now))
            .expiration(Date.from(expiration))
            .signWith(key, Jwts.SIG.HS256)
            .compact();

        return Map.of(
            "access_token", token,
            "token_type", "Bearer",
            "expires_in", 86400,
            "username", username,
            "roles", roles
        );
    }

    /**
     * Genera un token de administrador.
     */
    @GetMapping("/admin-token")
    public Map<String, Object> generateAdminToken() {
        return generateToken(new TokenRequest("admin", List.of("ROLE_ADMIN", "ROLE_USER")));
    }

    /**
     * Genera un token de usuario normal.
     */
    @GetMapping("/user-token")
    public Map<String, Object> generateUserToken() {
        return generateToken(new TokenRequest("user", List.of("ROLE_USER")));
    }

    public record TokenRequest(String username, List<String> roles) {}
}
