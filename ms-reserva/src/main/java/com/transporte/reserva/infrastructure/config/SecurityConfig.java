package com.transporte.reserva.infrastructure.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletResponse;

/**
 * Configuración de seguridad para ms-reserva.
 *
 * Usa HMAC SHA-256 (clave secreta compartida) en lugar de JWK/Keycloak
 * para permitir testing local sin necesidad de un servidor OAuth2 externo.
 *
 * En producción, cambiar a JWK Set URI de Keycloak.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {

    @Value("${app.security.jwt.secret:transporte-super-secret-key-for-hmac-sha256-must-be-long-enough}")
    private String jwtSecret;

    private final JwtAuthConverter jwtAuthConverter;

    public SecurityConfig(JwtAuthConverter jwtAuthConverter) {
        this.jwtAuthConverter = jwtAuthConverter;
    }

    /**
     * Bean JwtDecoder usando HMAC SHA-256.
     * Valida tokens firmados con la misma clave secreta.
     */
    @Bean
    public JwtDecoder jwtDecoder() {
        SecretKeySpec secretKey = new SecretKeySpec(
            jwtSecret.getBytes(StandardCharsets.UTF_8),
            "HmacSHA256"
        );
        return NimbusJwtDecoder.withSecretKey(secretKey)
            .macAlgorithm(MacAlgorithm.HS256)
            .build();
    }

    /**
     * Cadena de seguridad CON OAuth2 JWT.
     * Seguridad habilitada por defecto.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(authz -> authz
                // Health checks y documentación públicos
                .requestMatchers("/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                // Endpoint de token público (solo para testing)
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/token").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/**").permitAll()
                // RBAC: GET accesible a USER y ADMIN
                .requestMatchers(HttpMethod.GET, "/api/v1/reservas/**").hasAnyRole("USER", "ADMIN")
                // RBAC: POST, PUT, DELETE solo ADMIN
                .requestMatchers(HttpMethod.POST, "/api/v1/reservas/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/v1/reservas/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/reservas/**").hasRole("ADMIN")
                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthConverter))
                .authenticationEntryPoint(this::onAuthenticationFailure)
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json");
                    response.getWriter().write(
                        "{\"timestamp\":\"" + java.time.Instant.now() + "\"," +
                        "\"status\":403," +
                        "\"error\":\"Forbidden\"," +
                        "\"message\":\"No tiene permisos suficientes para acceder a este recurso\"}"
                    );
                })
            )
            .build();
    }

    private void onAuthenticationFailure(jakarta.servlet.http.HttpServletRequest request,
                                          jakarta.servlet.http.HttpServletResponse response,
                                          org.springframework.security.core.AuthenticationException authException)
            throws java.io.IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.getWriter().write(
            "{\"timestamp\":\"" + java.time.Instant.now() + "\"," +
            "\"status\":401," +
            "\"error\":\"Unauthorized\"," +
            "\"message\":\"Token JWT inválido o expirado\"}"
        );
    }
}
