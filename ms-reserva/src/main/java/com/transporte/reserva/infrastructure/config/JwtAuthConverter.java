package com.transporte.reserva.infrastructure.config;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * JwtAuthenticationConverter personalizado para extraer roles de Keycloak.
 *
 * Formato JWT Keycloak:
 * {
 *   "realm_access": {
 *     "roles": ["ROLE_USER", "ROLE_ADMIN"]
 *   },
 *   "preferred_username": "usuario",
 *   "sub": "123456"
 * }
 */
@Component
public class JwtAuthConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final JwtGrantedAuthoritiesConverter defaultGrantedAuthoritiesConverter = new JwtGrantedAuthoritiesConverter();

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        // Authorities por defecto (scope, authorities claims)
        Collection<GrantedAuthority> authorities = Stream.concat(
            defaultGrantedAuthoritiesConverter.convert(jwt).stream(),
            extractRealmRoles(jwt).stream()
        ).collect(Collectors.toSet());

        return new JwtAuthenticationToken(jwt, authorities, getPrincipalName(jwt));
    }

    /**
     * Extrae los roles del claim 'realm_access.roles' (formato Keycloak).
     */
    @SuppressWarnings("unchecked")
    private Collection<GrantedAuthority> extractRealmRoles(Jwt jwt) {
        Set<GrantedAuthority> authorities = new HashSet<>();
        Object realmAccess = jwt.getClaim("realm_access");

        if (realmAccess instanceof Map<?, ?>) {
            Object roles = ((Map<String, Object>) realmAccess).get("roles");
            if (roles instanceof Collection<?>) {
                ((Collection<String>) roles).forEach(role -> 
                    authorities.add(new SimpleGrantedAuthority(role))
                );
            }
        }
        return authorities;
    }

    /**
     * Obtiene el nombre del usuario (preferred_username o sub).
     */
    private String getPrincipalName(Jwt jwt) {
        String username = jwt.getClaimAsString("preferred_username");
        return username != null ? username : jwt.getSubject();
    }
}
