# Changelog

Todos los cambios notables de este proyecto se documentan en este archivo.

El formato está basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/),
y este proyecto sigue [Semantic Versioning](https://semver.org/lang/es/).

## [1.0.0] - 2026-06-15

### Added

- **Microservicios**:
  - `ms-lib-config-server` (Spring Cloud Config, perfil `native`)
  - `ms-lib-registry-server` (Eureka Service Discovery)
  - `ms-lib-api-gateway` (Spring Cloud Gateway reactivo + WebFlux)
  - `ms-reserva` (Gestión de Reservas, arquitectura hexagonal)

- **ms-reserva (Hexagonal)**:
  - Domain: entidad `Reserva` inmutable con `Builder` y validación de invariantes
  - Application: `ReservaServiceImpl` con `@Transactional`
  - Infrastructure: controllers REST, DTOs con validación JSR-380, mapper
  - Persistencia JPA: `ReservaEntity`, `ReservaJpaRepository`, `ReservaRepositoryAdapter`
  - Clientes Feign: `ClienteFeignClient`, `ProgramacionFeignClient`, `DestinoFeignClient` con Resilience4j
  - Fallback con `FeignFallbackFactory`
  - `GlobalExceptionHandler` con respuestas JSON estructuradas

- **Seguridad**:
  - OAuth2 Resource Server con JWT (HMAC SHA-256)
  - `SecurityConfig` con `SecurityFilterChain`, CSRF deshabilitado, sesión STATELESS
  - `JwtAuthConverter` que mapea `realm_access.roles` (formato Keycloak) → `ROLE_*`
  - Doble RBAC: `HttpSecurity` + `@PreAuthorize`
  - Endpoints públicos: `/actuator/health/**`, `/v3/api-docs/**`, `/swagger-ui/**`, `/api/v1/auth/**`
  - `AuthController` con generación de tokens para testing
  - Manejo de 401/403 con JSON estructurado

- **API Gateway**:
  - Rutas declaradas con `Path` predicate y `lb://` para service discovery
  - `StripPrefix=2` para reescritura de paths
  - `RateLimitFilter` con Bucket4j (Token Bucket, 20 req/s/IP)
  - Headers `X-Rate-Limit-*` y `Retry-After`
  - CORS configurable

- **Base de datos**:
  - PostgreSQL 15 con esquema `reserva` (PK, CHECK constraints, índices)
  - `schema.sql` con DDL + 4 reservas de prueba
  - HikariCP con pool optimizado (20 conexiones máx, 5 mínimo)

- **Resiliencia**:
  - Resilience4j Circuit Breaker (sliding window 10, failure rate 50%)
  - Retry con backoff exponencial (max 2 attempts)
  - TimeLimiter (timeout 2s)

- **Observabilidad**:
  - Spring Boot Actuator con endpoints `health`, `info`, `metrics`, `prometheus`
  - Liveness y readiness probes
  - Micrometer + Prometheus
  - Tracing con Zipkin (cliente configurado, server opcional)
  - Logging con MDC: `${spring.application.name},%X{traceId},%X{spanId}`

- **Documentación API**:
  - SpringDoc OpenAPI 3 con Swagger UI en `/swagger-ui.html`
  - Anotaciones `@Operation`, `@ApiResponse`, `@Tag` en controllers

- **Infraestructura**:
  - `docker-compose.yml` con 5 servicios (4 MS + Postgres)
  - Red bridge `transporte-net`
  - Volumen persistente `transporte_postgres_data`
  - Healthchecks de Docker para todos los servicios
  - `depends_on` con `condition: service_healthy`
  - `start.ps1` para Windows: compila + levanta + espera health checks

- **Documentación**:
  - `README.md` con quickstart
  - `INSTALL.md` con guía de instalación detallada
  - `ARCHITECTURE.md` con diseño, ADRs, diagramas
  - `SECURITY.md` con detalle completo de seguridad
  - `API.md` con documentación de endpoints
  - `DEVELOPER.md` con guía para desarrolladores
  - `TESTING.md` con guía de pruebas end-to-end
  - `CHANGELOG.md` (este archivo)
  - `LICENSE` (MIT)

### Credenciales de desarrollo

| Servicio | Usuario | Contraseña |
|---|---|---|
| Eureka | `eurekaadmin` | `eurekasecret2024` |
| Config Server | `configadmin` | `configsecret2024` |
| PostgreSQL | `reserva_user` | `reserva_pass` |
| JWT HMAC | (clave en variable) | `transporte-super-secret-key-for-hmac-sha256-must-be-long-enough-32bytes` |

> **⚠️ Estas son credenciales de desarrollo**. En producción, todas deben rotarse y moverse a un vault.

### Notas de seguridad

- El `AuthController` expone 3 endpoints públicos (`/api/v1/auth/**`) solo para testing. En producción debe eliminarse o restringirse al perfil `dev`.
- Las credenciales en `application*.yml` y `docker-compose.yml` son placeholders. En producción, usar variables de entorno o un secret manager.
- `fail-fast=false` en `spring.config.import` permite que los servicios arranquen aunque el Config Server esté caído (con config local de fallback).

### Limitaciones conocidas

- El rate limit es **in-memory** (single-node). Para producción multi-instancia, migrar a Redis Bucket4j.
- Keycloak **no está incluido** en `docker-compose.yml` (es un requisito opcional). El cliente JWT está listo para conectarse vía JWK Set URI.
- Los microservicios externos `ms-cliente`, `ms-programacion` y `ms-destino` **no están implementados** (Feign clients apuntan a URLs esperadas, pero no hay JARs). El `FeignFallbackFactory` mitiga la ausencia devolviendo `false` o lanzando `ExternalServiceException`.
- No hay tests unitarios / de integración automatizados en este release (estructura preparada en `DEVELOPER.md`).

[1.0.0]: #100---2026-06-15
