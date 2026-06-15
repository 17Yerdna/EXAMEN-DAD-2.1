# SECURITY.md — Seguridad del sistema

> Este documento detalla **toda la superficie de seguridad** del proyecto: autenticación, autorización, firma de tokens, manejo de claves, rate limiting, y configuración para entornos productivos (Keycloak, rotación de secretos, etc.).

---

## Índice

1. [Visión general de seguridad](#1-visión-general-de-seguridad)
2. [Modelo de autenticación: JWT HMAC SHA-256](#2-modelo-de-autenticación-jwt-hmac-sha-256)
3. [Generación de tokens (testing)](#3-generación-de-tokens-testing)
4. [Validación de tokens en ms-reserva](#4-validación-de-tokens-en-ms-reserva)
5. [RBAC: autorización por roles](#5-rbac-autorización-por-roles)
6. [Migración a Keycloak / IdP real](#6-migración-a-keycloak--idp-real)
7. [Rate Limiting (API Gateway)](#7-rate-limiting-api-gateway)
8. [Seguridad de Eureka y Config Server](#8-seguridad-de-eureka-y-config-server)
9. [Validación de entrada](#9-validación-de-entrada)
10. [Manejo de errores y respuesta segura](#10-manejo-de-errores-y-respuesta-segura)
11. [Secretos y variables de entorno](#11-secretos-y-variables-de-entorno)
12. [Producción: checklist de seguridad](#12-producción-checklist-de-seguridad)

---

## 1. Visión general de seguridad

El sistema implementa defensa en profundidad con **5 capas independientes**:

| # | Capa | Implementación | Archivo |
|---|---|---|---|
| 1 | **Rate limiting perimetral** | Bucket4j en API Gateway | `RateLimitFilter.java` |
| 2 | **Autenticación y autorización** | OAuth2 Resource Server con JWT (HMAC SHA-256) | `SecurityConfig.java` |
| 3 | **Conversión de claims a roles Spring** | `JwtAuthConverter` mapea `realm_access.roles` → `ROLE_*` | `JwtAuthConverter.java` |
| 4 | **Validación de DTO (JSR-380)** | `@NotBlank`, `@Size`, `@FutureOrPresent` | `ReservaRequestDTO.java` |
| 5 | **Invariantes de dominio** | Validaciones en constructor de `Reserva` | `Reserva.java` |
| 6 | **CHECK constraints en BD** | Longitudes y `fecha >= CURRENT_DATE` | `schema.sql` |

Si un atacante evade la capa 1 (rate limit) y 2 (JWT), todavía choca con 3, 4 y 5.

---

## 2. Modelo de autenticación: JWT HMAC SHA-256

### 2.1 ¿Por qué JWT?

- **Stateless**: no requiere sesión en servidor, escala horizontal sin sticky sessions.
- **Cross-domain**: el mismo token sirve para ms-reserva, API Gateway, o cualquier MS downstream.
- **Estándar**: OAuth2 + OpenID Connect (OIDC) lo usan.
- **Inspeccionable**: el cliente puede leer el payload (no la firma) y conocer su rol/expiración.

### 2.2 ¿Por qué HMAC SHA-256 y no RSA / ECDSA?

| Algoritmo | Ventaja | Desventaja |
|---|---|---|
| **HS256 (HMAC SHA-256)** | Simétrico, simple, 1 sola clave | La misma clave firma y valida → ambas partes deben tenerla |
| **RS256 (RSA)** | Asimétrico: solo el IdP firma; los validadores solo tienen la pública | Más lento, requiere PKI |
| **ES256 (ECDSA)** | Asimétrico, más rápido que RSA | Curva elíptica menos entendida |

Este proyecto usa **HS256** porque:
1. **No se monta Keycloak** (requisito del examen).
2. La migración a **Keycloak/JWK** es trivial (1 archivo de cambio).
3. HS256 es seguro siempre que la clave tenga ≥ 256 bits y solo la conozca el emisor/validador.

### 2.3 Estructura del token

```json
// Header
{
  "alg": "HS256",
  "typ": "JWT"
}

// Payload (claims)
{
  "sub": "admin",
  "preferred_username": "admin",
  "realm_access": {
    "roles": ["ROLE_ADMIN", "ROLE_USER"]
  },
  "iat": 1718457600,    // emitido
  "exp": 1718544000     // expira (24h después)
}
```

**Claims críticos**:
- `sub`: identificador del usuario (Spring lo usa como `principal`).
- `preferred_username`: nombre legible (mapeado a `user-name-attribute`).
- `realm_access.roles`: array de roles estilo Keycloak.
- `exp`: UNIX timestamp de expiración. Validado por `JwtDecoder` automáticamente.
- `iat`: UNIX timestamp de emisión.

### 2.4 ¿Quién firma y quién valida?

```
┌────────────────────┐                       ┌────────────────────┐
│   AuthController   │  (ms-reserva)         │   SecurityConfig   │  (ms-reserva)
│   POST /auth/token │                       │   JwtDecoder       │
│                    │                       │                    │
│  - Lee JWT_SECRET  │  ━━━mismo valor━━━▶  │  - Lee JWT_SECRET  │
│  - Firma HS256     │                       │  - Verifica firma  │
│  - Devuelve token  │                       │  - Verifica exp    │
└────────────────────┘                       └────────────────────┘
```

Ambos usan la misma clave (`app.security.jwt.secret`). En este proyecto **el emisor y el validador son el mismo MS** (`ms-reserva`). En producción con Keycloak, el emisor es Keycloak y los validadores son los MS clientes.

### 2.5 Clave secreta

```yaml
app:
  security:
    jwt:
      secret: ${JWT_SECRET:transporte-super-secret-key-for-hmac-sha256-must-be-long-enough-32bytes}
```

- **Default**: cadena de 72 caracteres ASCII = 576 bits > 256 bits requeridos por HS256.
- **Override por entorno**: `JWT_SECRET=tu-clave-real` como variable de entorno del contenedor.
- **NUNCA** commitear la clave real al repo (`.gitignore` excluye `.env`).

---

## 3. Generación de tokens (testing)

### 3.1 Endpoints públicos (solo dev)

`AuthController.java` expone **3 endpoints sin autenticación** para facilitar testing:

| Método | Path | Devuelve |
|---|---|---|
| `POST` | `/api/v1/auth/token` | Token con `username` y `roles` arbitrarios |
| `GET` | `/api/v1/auth/user-token` | Token de `user` con `["ROLE_USER"]` |
| `GET` | `/api/v1/auth/admin-token` | Token de `admin` con `["ROLE_ADMIN", "ROLE_USER"]` |

### 3.2 Ejemplos

```bash
# Generar token de admin
curl http://localhost:8081/api/v1/auth/admin-token

# Generar token con roles personalizados
curl -X POST http://localhost:8081/api/v1/auth/token \
  -H "Content-Type: application/json" \
  -d '{"username":"operador1","roles":["ROLE_USER","ROLE_OPERATOR"]}'

# Respuesta
{
  "access_token": "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJhZG1pbiI...",
  "token_type": "Bearer",
  "expires_in": 86400,
  "username": "admin",
  "roles": ["ROLE_ADMIN", "ROLE_USER"]
}
```

### 3.3 ⚠️ Advertencia de producción

> **Estos endpoints son SOLO para desarrollo/testing.** En producción:
> - Eliminarlos (`@PreAuthorize("denyAll")` o no publicar el `AuthController`).
> - Configurar `app.security.enabled=false` en perfil de dev.
> - El JWT debe venir de un **IdP real** (Keycloak, Auth0, Cognito, Okta).

---

## 4. Validación de tokens en ms-reserva

### 4.1 SecurityFilterChain

```java
@Bean
public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    return http
        .csrf(csrf -> csrf.disable())
        .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(authz -> authz
            .requestMatchers("/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll()
            .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
            .requestMatchers(HttpMethod.POST, "/api/v1/auth/token").permitAll()
            .requestMatchers(HttpMethod.GET, "/api/v1/auth/**").permitAll()
            .requestMatchers(HttpMethod.GET, "/api/v1/reservas/**").hasAnyRole("USER", "ADMIN")
            .requestMatchers(HttpMethod.POST, "/api/v1/reservas/**").hasRole("ADMIN")
            .requestMatchers(HttpMethod.PUT, "/api/v1/reservas/**").hasRole("ADMIN")
            .requestMatchers(HttpMethod.DELETE, "/api/v1/reservas/**").hasRole("ADMIN")
            .anyRequest().authenticated()
        )
        .oauth2ResourceServer(oauth2 -> oauth2
            .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthConverter))
            .authenticationEntryPoint(this::onAuthenticationFailure)
            .accessDeniedHandler(this::onAccessDenied)
        )
        .build();
}
```

### 4.2 Puntos clave

- **`csrf.disable()`**: stateless, no hay formularios ni cookies.
- **`STATELESS`**: cada request trae su token, no se crea sesión.
- **`permitAll`**: solo health, swagger, auth/token. Todo lo demás requiere autenticación.
- **`hasRole/hasAnyRole`**: Spring agrega automáticamente el prefijo `ROLE_`. Por eso mapeamos `realm_access.roles` a `ROLE_*` (ver § 4.3).
- **`oauth2ResourceServer.jwt(...)`**: activa el filtro OAuth2 Resource Server que valida el JWT en cada request y lo convierte en `Authentication`.

### 4.3 JwtAuthConverter

```java
public class JwtAuthConverter implements Converter<Jwt, AbstractAuthenticationToken> {
    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Collection<GrantedAuthority> authorities = Stream.concat(
            extractRealmRoles(jwt).stream(),
            extractResourceRoles(jwt).stream()
        ).collect(Collectors.toSet());

        return new JwtAuthenticationToken(jwt, authorities, getPrincipalName(jwt));
    }

    private Collection<String> extractRealmRoles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null) return Set.of();
        Object roles = realmAccess.get("roles");
        if (roles instanceof Collection<?> c) {
            return c.stream()
                .map(Object::toString)
                .map(role -> role.startsWith("ROLE_") ? role : "ROLE_" + role)
                .collect(Collectors.toSet());
        }
        return Set.of();
    }
}
```

**Mapeo clave**:

| Claim en JWT | Rol Spring Security |
|---|---|
| `"roles": ["USER"]` | `ROLE_USER` |
| `"roles": ["ROLE_ADMIN"]` | `ROLE_ADMIN` (no se duplica el prefijo) |
| `"roles": ["admin"]` | `ROLE_admin` (case-sensitive, se recomienda uppercase) |

### 4.4 Manejo de errores de seguridad

`SecurityConfig.onAuthenticationFailure` (401):
```json
{
  "timestamp": "2026-06-15T12:00:00Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "Token JWT inválido o expirado"
}
```

`SecurityConfig.onAccessDenied` (403):
```json
{
  "timestamp": "2026-06-15T12:00:00Z",
  "status": 403,
  "error": "Forbidden",
  "message": "No tiene permisos suficientes para acceder a este recurso"
}
```

Ambos handlers devuelven JSON en vez de la página HTML por defecto de Spring.

---

## 5. RBAC: autorización por roles

### 5.1 Matriz de permisos

| Endpoint | USER | ADMIN | Anónimo |
|---|---|---|---|
| `GET /actuator/health/**` | ✅ | ✅ | ✅ |
| `GET /v3/api-docs/**`, `/swagger-ui/**` | ✅ | ✅ | ✅ |
| `POST /api/v1/auth/token` | ✅ | ✅ | ✅ |
| `GET /api/v1/auth/user-token` | ✅ | ✅ | ✅ |
| `GET /api/v1/auth/admin-token` | ✅ | ✅ | ✅ |
| `GET /api/v1/reservas` | ✅ | ✅ | ❌ 401 |
| `GET /api/v1/reservas/{nro}` | ✅ | ✅ | ❌ 401 |
| `GET /api/v1/reservas/por-fecha` | ✅ | ✅ | ❌ 401 |
| `GET /api/v1/reservas/por-cliente/{codCli}` | ✅ | ✅ | ❌ 401 |
| `POST /api/v1/reservas` | ❌ 403 | ✅ | ❌ 401 |
| `PUT /api/v1/reservas/{nro}` | ❌ 403 | ✅ | ❌ 401 |
| `DELETE /api/v1/reservas/{nro}` | ❌ 403 | ✅ | ❌ 401 |

### 5.2 Doble validación: HttpSecurity + @PreAuthorize

Se aplica RBAC en **dos puntos** (defensa en profundidad):

1. **`HttpSecurity` en `SecurityConfig`**: matching por path + método.
   ```java
   .requestMatchers(HttpMethod.GET, "/api/v1/reservas/**").hasAnyRole("USER", "ADMIN")
   ```

2. **`@PreAuthorize` en el método del controller**:
   ```java
   @GetMapping("/{nroReser}")
   @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
   public ResponseEntity<...> obtenerReserva(...) { ... }
   ```

Si por error un endpoint queda desprotegido en `HttpSecurity`, el `@PreAuthorize` lo bloquea. Y viceversa.

### 5.3 Habilitar seguridad a nivel de método

```java
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig { ... }
```

> Spring Security 6+ usa `@EnableMethodSecurity` (antes era `@EnableGlobalMethodSecurity`, deprecado).

---

## 6. Migración a Keycloak / IdP real

### 6.1 Paso 1: Levantar Keycloak

```bash
docker run -d --name keycloak \
  -p 8080:8080 \
  -e KEYCLOAK_ADMIN=admin \
  -e KEYCLOAK_ADMIN_PASSWORD=admin \
  quay.io/keycloak/keycloak:24.0 \
  start-dev
```

### 6.2 Paso 2: Crear realm y cliente

1. Entrar a http://localhost:8080 (admin/admin).
2. **Create Realm** → nombre: `transporte`.
3. **Realm settings** → anotar el `Issuer` (ej. `http://keycloak:8080/realms/transporte`).
4. **Clients** → Create client → nombre: `ms-reserva` → enable **Client authentication** → guardar.
5. **Realm roles** → crear roles `USER` y `ADMIN`.
6. **Users** → crear usuario → asignar rol.

### 6.3 Paso 3: Cambiar ms-reserva a JWK

En `application.yml` o `ms-reserva.yml` (Config Server):

```yaml
app:
  security:
    jwt:
      issuer-uri: http://keycloak:8080/realms/transporte
      jwk-set-uri: http://keycloak:8080/realms/transporte/protocol/openid-connect/certs
```

Y eliminar / comentar:

```yaml
# secret: ${JWT_SECRET:...}    # ya no se usa
```

### 6.4 Paso 4: Cambiar SecurityConfig

```java
@Bean
public JwtDecoder jwtDecoder(
        @Value("${app.security.jwt.jwk-set-uri}") String jwkSetUri) {
    return NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
}
```

**¡Listo!** El resto del código (`JwtAuthConverter`, `@PreAuthorize`, controllers) no necesita cambios. La migración es ~5 líneas.

### 6.5 Paso 5: Eliminar AuthController

En producción:
- Marcar `AuthController` con `@Profile("dev")` para que solo exista en desarrollo.
- O eliminarlo y crear un `dev-only` profile.

```java
@RestController
@RequestMapping("/api/v1/auth")
@Profile("dev")   // <-- solo existe en dev
public class AuthController { ... }
```

---

## 7. Rate Limiting (API Gateway)

### 7.1 Implementación: Bucket4j (Token Bucket)

```java
@Component
public class RateLimitFilter implements WebFilter {

    private final Map<String, Bucket> bucketCache = new ConcurrentHashMap<>();
    private static final int CAPACITY = 20;
    private static final Duration PERIOD = Duration.ofSeconds(1);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String clientIp = getClientIp(exchange);
        Bucket bucket = bucketCache.computeIfAbsent(clientIp, k -> createNewBucket());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

        if (probe.isConsumed()) {
            exchange.getResponse().getHeaders().add("X-Rate-Limit-Limit", "20");
            exchange.getResponse().getHeaders().add("X-Rate-Limit-Remaining",
                String.valueOf(probe.getRemainingTokens()));
            return chain.filter(exchange);
        } else {
            // 429 Too Many Requests
            ...
        }
    }
}
```

### 7.2 Algoritmo Token Bucket

```
        20 tokens (capacity)
        ┌─────────────────┐
        │                 │
        ▼                 │
   ┌────────┐  consume  ┌────────┐
   │ Bucket │ ────────▶ │ Request│
   │        │  1 token  └────────┘
   │        │
   │  +1 t/s│  (refill)
   └────────┘
```

- **Capacity**: 20 tokens (ráfaga máxima).
- **Refill**: +20 tokens/segundo (suaviza tráfico).
- **Por IP**: cada cliente tiene su propio bucket.
- **In-memory**: `ConcurrentHashMap`. Single-node.

### 7.3 Headers de respuesta

| Header | Significado | Ejemplo |
|---|---|---|
| `X-Rate-Limit-Limit` | Capacidad máxima | `20` |
| `X-Rate-Limit-Remaining` | Tokens restantes | `15` |
| `X-Rate-Limit-Reset` | Segundos hasta refill completo | `1` |
| `Retry-After` | Segundos que el cliente debe esperar | `1` |

### 7.4 Respuesta cuando se excede

```http
HTTP/1.1 429 Too Many Requests
Content-Type: application/json
X-Rate-Limit-Limit: 20
X-Rate-Limit-Remaining: 0
X-Rate-Limit-Reset: 1
Retry-After: 1
```

(No hay body; el cliente debe esperar `Retry-After` segundos.)

### 7.5 Limitaciones y mejoras

**Limitación actual**: in-memory, single-node. Si el Gateway corre en 2 réplicas, cada una tiene su propio map → el límite efectivo es 2×20 = 40 req/s/IP.

**Mejoras para producción**:

1. **Redis Bucket4j** (compartido entre réplicas):
   ```xml
   <dependency>
       <groupId>com.bucket4j</groupId>
       <artifactId>bucket4j-redis</artifactId>
       <version>8.10.1</version>
   </dependency>
   ```

2. **Resilience4j RateLimiter** con backend distribuido.

3. **nginx/HAProxy** en frente del Gateway (rate limit L4 antes de llegar al MS).

---

## 8. Seguridad de Eureka y Config Server

### 8.1 Eureka

```yaml
spring:
  security:
    user:
      name: ${EUREKA_USER:eurekaadmin}
      password: ${EUREKA_PASSWORD:eurekasecret2024}
```

- HTTP Basic en `/eureka/**`.
- Las credenciales viajan en la URL del cliente:
  ```yaml
  eureka:
    client:
      service-url:
        defaultZone: http://eurekaadmin:eurekasecret2024@ms-lib-registry-server:8761/eureka/
  ```
- En producción: usar **HTTPS** y credenciales rotadas o tokens JWT de servicio.

### 8.2 Config Server

```yaml
spring:
  security:
    user:
      name: ${CONFIG_USER:configadmin}
      password: ${CONFIG_PASSWORD:configsecret2024}
```

- Misma protección HTTP Basic.
- Los clientes la invocan con `fail-fast=false` para resiliencia.

### 8.3 Riesgos

- **Credenciales en el repo**: en este proyecto están como defaults de dev. En producción:
  - Mover a **Vault** (HashiCorp Vault, Spring Cloud Config + Vault backend).
  - Usar **Kubernetes Secrets** + variables de entorno.
  - Rotar cada 90 días.

---

## 9. Validación de entrada

### 9.1 DTO con JSR-380

```java
public record ReservaRequestDTO(
    @NotBlank(message = "El número de reserva es obligatorio")
    @Size(min = 8, max = 8, message = "El número de reserva debe tener exactamente 8 caracteres")
    String nroReser,

    @NotNull(message = "La fecha de reserva es obligatoria")
    @FutureOrPresent(message = "La fecha de reserva no puede ser en el pasado")
    @JsonFormat(pattern = "yyyy-MM-dd")
    LocalDate fechaReser,

    @NotNull(message = "La hora de reserva es obligatoria")
    @JsonFormat(pattern = "HH:mm:ss")
    LocalTime horaReser,

    @NotBlank @Size(min = 5, max = 5)
    String codCli,

    @NotNull Integer idProg,

    @NotBlank @Size(min = 4, max = 4)
    String codDest
) {}
```

### 9.2 Triple validación (defensa en profundidad)

```
┌──────────────────────────────────────────────────────────┐
│  Capa 1: DTO (JSR-380)                                  │
│  - @NotBlank, @Size, @FutureOrPresent                   │
│  - Falla → 400 Bad Request con detalle por campo        │
└──────────────────────────────────────────────────────────┘
                            ▼
┌──────────────────────────────────────────────────────────┐
│  Capa 2: Dominio (constructor de Reserva)               │
│  - Longitudes exactas (8/5/4)                           │
│  - fechaReser >= LocalDate.now()                        │
│  - Falla → IllegalArgumentException → 400               │
└──────────────────────────────────────────────────────────┘
                            ▼
┌──────────────────────────────────────────────────────────┐
│  Capa 3: Base de datos (CHECK constraints)              │
│  - chk_nro_reser_length, chk_cod_cli_length, etc.       │
│  - chk_fecha_reser_no_pasada                            │
│  - Falla → SQLException → 500                           │
└──────────────────────────────────────────────────────────┘
```

### 9.3 Respuesta de error de validación

```json
{
  "timestamp": "2026-06-15T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Errores de validación en los datos de entrada",
  "errors": {
    "nroReser": "El número de reserva debe tener exactamente 8 caracteres",
    "codCli": "El código de cliente debe tener exactamente 5 caracteres"
  }
}
```

---

## 10. Manejo de errores y respuesta segura

### 10.1 GlobalExceptionHandler

| Excepción | HTTP Status | Error code |
|---|---|---|
| `MethodArgumentNotValidException` | 400 | `Bad Request` |
| `BusinessException` | 400 | `Business Rule Violation` |
| `ReservaNotFoundException` | 404 | `Not Found` |
| `AccessDeniedException` | 403 | `Forbidden` |
| `AuthenticationException` | 401 | `Unauthorized` |
| `ExternalServiceException` | 503 | `Service Unavailable` |
| `Exception` (catch-all) | 500 | `Internal Server Error` |

### 10.2 Política de mensajes

- **400 / 404 / 503**: mensaje específico del error (legible, sin stacktrace).
- **500**: mensaje genérico `"Ha ocurrido un error inesperado. Contacte al administrador."` (NO se filtra la causa raíz al cliente).
- El stacktrace completo se loguea en el servidor (con MDC para correlación) pero **nunca** en la respuesta.

### 10.3 Ejemplo de respuesta 500

```json
{
  "timestamp": "2026-06-15T12:00:00Z",
  "status": 500,
  "error": "Internal Server Error",
  "message": "Ha ocurrido un error inesperado. Contacte al administrador."
}
```

El log en el servidor:
```
ERROR [ms-reserva,a1b2c3,...] c.t.reserva.handler.GlobalExceptionHandler : Error interno del servidor: NullPointerException at com.transporte.reserva...
```

---

## 11. Secretos y variables de entorno

### 11.1 Lista de secretos del sistema

| Variable | Default (dev) | Descripción |
|---|---|---|
| `JWT_SECRET` | `transporte-super-secret-key-...` | Clave HMAC SHA-256 (ms-reserva) |
| `EUREKA_USER` | `eurekaadmin` | Usuario Eureka |
| `EUREKA_PASSWORD` | `eurekasecret2024` | Password Eureka |
| `CONFIG_USER` | `configadmin` | Usuario Config Server |
| `CONFIG_PASSWORD` | `configsecret2024` | Password Config Server |
| `KEYCLOAK_ISSUER_URI` | `http://keycloak:8080/realms/transporte` | (futuro) Keycloak issuer |
| `KEYCLOAK_JWK_SET_URI` | `http://keycloak:8080/realms/transporte/protocol/openid-connect/certs` | (futuro) JWKS |
| `DB_USER` | `reserva_user` | Usuario Postgres |
| `DB_PASSWORD` | `reserva_pass` | Password Postgres |

### 11.2 Cómo se pasan

`docker-compose.yml`:

```yaml
ms-reserva:
  environment:
    JWT_SECRET: transporte-super-secret-key-for-hmac-sha256-must-be-long-enough-32bytes
    DB_USER: reserva_user
    DB_PASSWORD: reserva_pass
    ...
```

### 11.3 Mejoras para producción

1. **No commitear secretos al repo**: usar `.env` (excluido por `.gitignore`):
   ```bash
   # .env
   JWT_SECRET=clave-real-de-256-bits
   DB_PASSWORD=clave-real-postgres
   ```
   Y en `docker-compose.yml`:
   ```yaml
   environment:
     JWT_SECRET: ${JWT_SECRET}
     DB_PASSWORD: ${DB_PASSWORD}
   ```

2. **Docker secrets** (Swarm) o **Kubernetes secrets**.

3. **Vault** + Spring Cloud Config backend `vault`.

4. **Rotación** de claves cada 90 días con `keycloak` o script propio.

---

## 12. Producción: checklist de seguridad

> Esta es la lista que un Security Engineer revisaría antes de promover a producción.

### 12.1 Autenticación y autorización
- [ ] Reemplazar HMAC SHA-256 por JWK (Keycloak) o IdP corporativo.
- [ ] Eliminar `AuthController` (`@Profile("!prod")` o quitarlo).
- [ ] Configurar expiración corta de tokens (≤ 1h) + refresh tokens.
- [ ] Implementar **token introspection** o **blacklist** de tokens revocados.
- [ ] Auditar logs de login (éxito y fallo).

### 12.2 Comunicación
- [ ] **TLS en todos los servicios** (Config, Eureka, Gateway, MS) con certificados válidos.
- [ ] **mTLS** entre MS (certificados de servicio).
- [ ] HTTPS en Eureka (`server.port=8443` + keytool).

### 12.3 Rate limiting
- [ ] Migrar a **Bucket4j Redis** (rate limit compartido entre réplicas).
- [ ] Configurar rate limit diferenciado por endpoint (no 20 req/s global).
- [ ] Implementar **circuit breaker** en Bucket4j (Redis down → fail-open con alerta).

### 12.4 Secretos
- [ ] Mover todos los secretos a **Vault / K8s Secrets**.
- [ ] Rotación automática de claves cada 90 días.
- [ ] No commitear `.env` ni `application-prod.yml` con secretos.

### 12.5 Validación
- [ ] **CORS estricto** en API Gateway: `allowedOriginPatterns: ["https://mi-frontend.com"]`.
- [ ] **CSRF** habilitado para endpoints con cookies (no stateless, así que probablemente no aplica).
- [ ] **Content-Type validation** en el Gateway (rechazar `text/plain` o `application/xml` si no se esperan).
- [ ] Tamaño máximo de request body (`spring.servlet.multipart.max-file-size=1MB`).

### 12.6 Logging y auditoría
- [ ] Centralizar logs (ELK, Splunk, Loki).
- [ ] Alertar en 5xx > 1% en 5 min.
- [ ] Alertar en 401 > X/min desde la misma IP (ataque de fuerza bruta).
- [ ] PII scrubbing en logs (no loguear tokens, contraseñas, datos personales).

### 12.7 Infraestructura
- [ ] **Network policies** (K8s): el Config Server solo acepta conexiones del Gateway.
- [ ] **WAF** en el API Gateway (AWS WAF, Cloudflare).
- [ ] **DDoS protection** a nivel CDN.
- [ ] **Vulnerability scanning** de imágenes Docker (Trivy, Snyk).
- [ ] **Secrets scanning** en CI/CD (git-secrets, TruffleHog).

### 12.8 OWASP Top 10 — verificaciones

| Riesgo | Estado | Mitigación |
|---|---|---|
| **A01 Broken Access Control** | ✅ Mitigado | RBAC en HttpSecurity + @PreAuthorize |
| **A02 Cryptographic Failures** | ⚠️ Parcial | HMAC en lugar de JWK; migrar a Keycloak |
| **A03 Injection** | ✅ Mitigado | JPA usa prepared statements; validaciones de entrada |
| **A04 Insecure Design** | ✅ Mitigado | Arquitectura hexagonal, separación de capas |
| **A05 Security Misconfiguration** | ⚠️ Parcial | Swagger público, AuthController en dev |
| **A06 Vulnerable Components** | ✅ | Dependencias actualizadas (Spring Boot 3.2.5) |
| **A07 Identification & Auth Failures** | ✅ | JWT con expiración, JwtAuthConverter |
| **A08 Software & Data Integrity** | ⚠️ Parcial | Sin firma de imágenes Docker |
| **A09 Logging & Monitoring** | ⚠️ Parcial | Logs estructurados; falta centralización |
| **A10 SSRF** | N/A | No hay fetching de URLs del lado del servidor |

---

## Apéndice A: comandos útiles de seguridad

```bash
# Decodificar un JWT (sin verificar firma, solo ver payload)
echo "eyJhbGciOi..." | cut -d. -f2 | base64 -d 2>/dev/null

# Verificar la firma con openssl
echo -n "eyJhbGciOi...eyJzdWIi..." | \
  openssl dgst -sha256 -hmac "transporte-super-secret-key-..." -binary | \
  base64

# Generar una nueva clave segura
openssl rand -base64 48

# Verificar headers de un endpoint
curl -I http://localhost:8080/api/v1/reservas
```
