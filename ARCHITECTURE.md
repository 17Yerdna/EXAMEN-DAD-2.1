# ARCHITECTURE.md — Diseño del sistema

> Este documento explica **cómo está construido el sistema**, las decisiones arquitectónicas, los patrones aplicados y cómo los componentes se comunican entre sí.

---

## Índice

1. [Visión general](#1-visión-general)
2. [Diagrama lógico](#2-diagrama-lógico)
3. [Comunicación entre servicios](#3-comunicación-entre-servicios)
4. [Config Server (modo `native`)](#4-config-server-modo-native)
5. [Eureka (Service Discovery)](#5-eureka-service-discovery)
6. [API Gateway](#6-api-gateway)
7. [ms-reserva: Arquitectura Hexagonal](#7-ms-reserva-arquitectura-hexagonal)
8. [Persistencia](#8-persistencia)
9. [Resiliencia: Resilience4j + Feign](#9-resiliencia-resilience4j--feign)
10. [Observabilidad](#10-observabilidad)
11. [Seguridad: visión global](#11-seguridad-visión-global)
12. [Decisiones de diseño (ADRs)](#12-decisiones-de-diseño-adrs)

---

## 1. Visión general

El sistema es una **arquitectura de microservicios** Spring Boot que implementa el caso de uso de **gestión de reservas de transporte terrestre**. Sigue el patrón de **infraestructura como código** (todo definido en YAML) y **Container First** (todo se ejecuta en Docker).

### 1.1 Principios aplicados

- **Single Responsibility**: cada MS tiene un propósito claro (config, discovery, routing, dominio).
- **Configuración externa**: nunca credenciales ni URLs hardcodeadas fuera de `application.yml` y variables de entorno.
- **Stateless services**: ms-reserva no guarda sesiones (JWT, no cookies).
- **Fail-fast en arranque, fail-soft en runtime**: si el Config Server no está disponible, el servicio arranca con config local de fallback.
- **Defense in depth**: validación en DTO (JSR-380), dominio (invariantes), y BD (CHECK constraints).
- **Cloud-native**: health checks, métricas, tracing, containerización.

### 1.2 Stack resumido

| Capa | Tecnología |
|---|---|
| Lenguaje | Java 17 |
| Framework | Spring Boot 3.2.5 |
| Spring Cloud | 2023.0.1 (Config, Eureka, Gateway) |
| Persistencia | Spring Data JPA + Hibernate + PostgreSQL 15 |
| Seguridad | Spring Security + OAuth2 Resource Server (JWT) |
| Service Discovery | Netflix Eureka |
| Config | Spring Cloud Config (modo `native`) |
| Routing | Spring Cloud Gateway (WebFlux reactivo) |
| Resiliencia | Resilience4j (CB, Retry, TimeLimiter) + OpenFeign |
| Rate Limit | Bucket4j (Token Bucket) |
| Observabilidad | Micrometer + Prometheus + Zipkin + Spring Boot Actuator |
| API Docs | SpringDoc OpenAPI (Swagger 3) |
| Build | Maven 3.8+ |
| Runtime | Docker + Docker Compose v2 |

---

## 2. Diagrama lógico

```
┌──────────────────────────────────────────────────────────────────────┐
│                          Cliente (browser/Postman)                   │
│                       Authorization: Bearer <jwt>                    │
└────────────────────────────────┬─────────────────────────────────────┘
                                 │
                                 ▼
┌──────────────────────────────────────────────────────────────────────┐
│              ms-lib-api-gateway  (WebFlux, Netty, :8080)             │
│   ┌─────────────────────────────────────────────────────────────┐    │
│   │  RateLimitFilter  (Bucket4j — 20 req/s por IP)              │    │
│   │  CORS Filter                                                │    │
│   │  Routes:                                                    │    │
│   │    /api/v1/reservas/**  →  StripPrefix=2  →  lb://ms-reserva│    │
│   │    /v3/api-docs/**      →  RewritePath    →  lb://ms-reserva│    │
│   └─────────────────────────────────────────────────────────────┘    │
└───────────┬──────────────────────────────────────────┬───────────────┘
            │ (registra / consulta instancias)         │ (enruta)
            ▼                                          ▼
┌──────────────────────────┐         ┌──────────────────────────────────┐
│ ms-lib-registry-server   │         │         ms-reserva  (:8081)      │
│ Eureka  (:8761)          │         │  ┌──────────────────────────┐    │
│   registry, dashboard    │         │  │  Arquitectura Hexagonal  │    │
│   autenticado Basic Auth │         │  │  domain / application /   │    │
└──────────────────────────┘         │  │  infrastructure          │    │
                                     │  └──────────────────────────┘    │
                                     │                                  │
                                     │  ┌──────────────────────────┐    │
                                     │  │  Security: HMAC SHA-256  │    │
                                     │  │  JWT (compatible Keycloak│    │
                                     │  │  OpenAPI/Swagger UI      │    │
                                     │  └──────────────────────────┘    │
                                     └────┬───────────────┬─────────────┘
                                          │               │
                              (JPA)       │               │  (OpenFeign + Resilience4j)
                                          ▼               ▼
                          ┌──────────────────────┐   ┌──────────────────────┐
                          │   PostgreSQL 15      │   │  ms-cliente  (:8082) │
                          │   db_reserva         │   │  ms-prog    (:8083)  │
                          │   tabla: reserva     │   │  ms-destino (:8084)  │
                          └──────────────────────┘   └──────────────────────┘

   Configuración centralizada:
   ┌──────────────────────────────────────────────────────────────────┐
   │  ms-lib-config-server (:8888)                                   │
   │  Perfil: native  →  classpath:/config/{application,ms-reserva}  │
   │  Autenticado HTTP Basic                                         │
   └──────────────────────────────────────────────────────────────────┘
```

### 2.1 Diagrama de despliegue (Docker)

```
┌──── red: transporte-net (bridge) ────────────────────────────┐
│                                                              │
│   postgres (5432)         ms-lib-config-server (8888)        │
│   ms-lib-registry-server  ms-lib-api-gateway (8080)          │
│   ms-reserva (8081)                                          │
│                                                              │
│   volumen: transporte_postgres_data                          │
└──────────────────────────────────────────────────────────────┘
              ▲
              │  publish 5432, 8080, 8081, 8761, 8888
              │
   ┌──────────┴──────────┐
   │  Host (Windows/Mac) │
   └─────────────────────┘
```

---

## 3. Comunicación entre servicios

### 3.1 Sinapsis cliente → MS-reserva (vía Gateway)

```
Cliente
  │
  │  1. GET /api/v1/reservas
  │     Header: Authorization: Bearer <jwt>
  ▼
API Gateway (:8080)
  │
  │  2. RateLimitFilter (Bucket4j) → si excede: 429
  │  3. CORS preflight (si aplica)
  │  4. Eureka lookup: ms-reserva
  │  5. StripPrefix=2 → /reservas
  ▼
ms-reserva (:8081)
  │
  │  6. SecurityFilterChain: valida JWT (HMAC SHA-256)
  │  7. JwtAuthConverter: extrae realm_access.roles → ROLE_*
  │  8. @PreAuthorize: hasAnyRole('USER','ADMIN')
  │  9. ReservaController → ReservaUseCase
  │ 10. ReservaServiceImpl valida refs externas (Feign) y persiste (JPA)
  ▼
PostgreSQL  /  ms-cliente / ms-programacion / ms-destino (Feign)
```

### 3.2 Comunicación asíncrona / eventos

Este proyecto **no usa** un bus de eventos. Toda la comunicación es **síncrona HTTP/REST**. Si se requiriera desacoplar (por ejemplo, notificar al cliente cuando se crea su reserva), el patrón recomendado sería:

- **Spring Cloud Stream** + **Kafka/RabbitMQ** (tópico `reservas.creadas`).
- Consumir en `ms-cliente` para enviar email/notificación.

### 3.3 Service Discovery flow

```
ms-reserva  ──(register)──▶  Eureka Server
                                 │
                                 │  (heartbeat cada 10s)
                                 │  (renovar lease)
ms-api-gateway ─(lookup)──▶  Eureka Server ──▶  ms-reserva (instancia IP:puerto)
```

---

## 4. Config Server (modo `native`)

### 4.1 ¿Por qué `native` y no `git`?

`git` requiere clonar un repositorio Git en el arranque. `native` lee los archivos YAML directamente desde el classpath (`src/main/resources/config/`). Ventajas:

- Arranque más rápido (sin clonar).
- Ideal para evaluación/examen (no hay que montar un repo Git externo).
- Desventaja: cambios requieren recompilar el Config Server.

### 4.2 Estructura servida

```
ms-lib-config-server/src/main/resources/
└── config/
    ├── application.yml       # Config común a TODOS los MS
    └── ms-reserva.yml        # Config específica de ms-reserva
```

URLs servidas:
- `http://configadmin:configsecret2024@localhost:8888/application/default`
- `http://configadmin:configsecret2024@localhost:8888/ms-reserva/default`

### 4.3 Seguridad del Config Server

- HTTP Basic Auth (`configadmin` / `configsecret2024`).
- Los clientes pasan las credenciales en la URL de import:
  ```yaml
  spring:
    config:
      import: "configserver:http://configadmin:configsecret2024@ms-lib-config-server:8888/?fail-fast=false"
  ```
- `fail-fast=false`: si el Config Server no responde, el cliente arranca con su config local embebida. Esto evita que un fallo del Config Server tire todo el sistema.

### 4.4 Por cliente, ¿qué se obtiene?

| Cliente | Config que recibe |
|---|---|
| ms-lib-registry-server | Eureka self-config + `application.yml` global |
| ms-lib-config-server | `application.yml` global + su propio yml |
| ms-lib-api-gateway | `application.yml` global + su propio yml (Rate Limit) |
| ms-reserva | `application.yml` global + `ms-reserva.yml` (datasource, JPA, Resilience4j, Feign, SpringDoc) |

---

## 5. Eureka (Service Discovery)

### 5.1 Configuración clave

```yaml
# ms-lib-registry-server
eureka:
  client:
    register-with-eureka: false   # el server no se registra a sí mismo
    fetch-registry: false         # el server no consulta a otros
  server:
    enable-self-preservation: true
    renewal-percent-threshold: 0.85
    eviction-interval-timer-in-ms: 60000
  instance:
    hostname: ms-lib-registry-server
    prefer-ip-address: false
    lease-renewal-interval-in-seconds: 10
    lease-expiration-duration-in-seconds: 30
```

### 5.2 ¿Por qué `register-with-eureka: false` en el server?

Es el **patrón estándar** para Eureka standalone: el servidor no se autoregistra. Solo recibe registros de los clientes.

### 5.3 Flujo

1. **ms-reserva arranca** → envía POST `/eureka/apps/MS-RESERVA` con su IP:puerto.
2. Eureka **almacena** la instancia en su registry (in-memory).
3. **ms-reserva** envía heartbeat cada 10s (`/eureka/apps/MS-RESERVA/instanceId` PUT).
4. Si Eureka no recibe heartbeat en 30s, la instancia se marca DOWN.
5. **API Gateway** consulta Eureka cada vez que recibe una request (`/api/v1/reservas/...`) y obtiene la lista de instancias `MS-RESERVA`.
6. Gateway hace **load balancing client-side** con `lb://ms-reserva` (Ribbon/LoadBalancerClient).

### 5.4 Dashboard

- URL: `http://localhost:8761`
- Credenciales: `eurekaadmin` / `eurekasecret2024` (HTTP Basic).
- Muestra: instancias registradas, estado, leases, réplicas.

---

## 6. API Gateway

### 6.1 ¿Por qué Spring Cloud Gateway y no Zuul?

- **Spring Cloud Gateway es reactivo** (WebFlux + Netty) → mejor rendimiento, menos threads bloqueados.
- Soporte nativo para **filtros** y **predicados** declarativos.
- Es la opción recomendada por Spring desde 2018.

### 6.2 Rutas declaradas

```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: ms-reserva
          uri: lb://ms-reserva
          predicates:
            - Path=/api/v1/reservas/**
          filters:
            - StripPrefix=2
            - AddRequestHeader=X-Forwarded-Proto, https
            - AddResponseHeader=X-Service-Name, ms-reserva
        - id: ms-reserva-swagger
          uri: lb://ms-reserva
          predicates:
            - Path=/v3/api-docs/**
          filters:
            - RewritePath=/v3/api-docs/(?<path>.*), /$\{path}/v3/api-docs
```

#### Desglose

| Ruta | Predicate | URI | Filtros |
|---|---|---|---|
| `/api/v1/reservas/**` | Path | `lb://ms-reserva` (Eureka lookup) | `StripPrefix=2` (saca `/api/v1` antes de reenviar) + headers |
| `/v3/api-docs/**` | Path | `lb://ms-reserva` | `RewritePath` (saca `/v3/api-docs/` y lo agrega de nuevo) |

### 6.3 Rate Limiting con Bucket4j

Implementado en `RateLimitFilter.java`:

```java
Bandwidth limit = Bandwidth.builder()
    .capacity(20)              // 20 tokens
    .refillIntervally(20, Duration.ofSeconds(1))  // +20 tokens/segundo
    .build();
```

- **Algoritmo**: Token Bucket (suaviza ráfagas).
- **Granularidad**: 1 bucket por IP (`ConcurrentHashMap<String, Bucket>`).
- **Respuesta OK**: agrega headers `X-Rate-Limit-Limit: 20` y `X-Rate-Limit-Remaining: <n>`.
- **Respuesta 429**: `Retry-After: <segundos>` + `X-Rate-Limit-Reset`.
- **Limitación**: in-memory, single-node. Para producción multi-instancia, usar **Redis Bucket4j** o **Resilience4j RateLimiter** distribuido.

### 6.4 CORS

```yaml
globalcors:
  cors-configurations:
    '[/**]':
      allowedOriginPatterns: "*"
      allowedMethods: "*"
      allowedHeaders: "*"
      allowCredentials: true
```

⚠️ En producción, **restringir `allowedOriginPatterns`** a los dominios del frontend.

### 6.5 Seguridad del Gateway

El Gateway **no valida JWT**. Solo enruta. La validación ocurre en **ms-reserva** (`SecurityConfig`). Esto permite que Swagger UI funcione sin token y que las métricas/actuator sean públicas.

---

## 7. ms-reserva: Arquitectura Hexagonal

### 7.1 ¿Qué es la Arquitectura Hexagonal (Ports & Adapters)?

Propuesta por Alistair Cockburn, separa el código en 3 capas concéntricas:

```
                  ┌─────────────────────────────────────┐
                  │   Infrastructure (adaptadores)      │
                  │   - REST controllers                │
                  │   - JPA repositories                │
                  │   - Feign clients                   │
                  │   - Security config                 │
                  │   - OpenAPI config                  │
                  │                                     │
                  │   ┌─────────────────────────────┐   │
                  │   │  Application (casos de uso) │   │
                  │   │  - ReservaServiceImpl       │   │
                  │   │                             │   │
                  │   │  ┌─────────────────────┐    │   │
                  │   │  │  Domain (núcleo)    │    │   │
                  │   │  │  - Reserva (entity) │    │   │
                  │   │  │  - Puertos (in/out) │    │   │
                  │   │  │  - Excepciones      │    │   │
                  │   │  └─────────────────────┘    │   │
                  │   └─────────────────────────────┘   │
                  └─────────────────────────────────────┘
```

**Regla de dependencia**: las capas externas pueden depender de las internas, **nunca al revés**. El `domain` no importa nada de Spring, JPA ni Feign.

### 7.2 Capas en este proyecto

#### 7.2.1 Domain (puro, sin frameworks)

```
domain/
├── model/Reserva.java                  # Entidad inmutable + Builder
├── exception/
│   ├── BusinessException.java          # Regla de negocio violada
│   ├── ReservaNotFoundException.java   # 404
│   └── ExternalServiceException.java   # 503 (Feign caído)
└── ports/
    ├── in/ReservaUseCase.java          # Puerto de entrada (lo que la app OFRECE)
    └── out/
        ├── ReservaRepositoryPort.java  # Puerto de salida (lo que la app NECESITA)
        ├── ClienteValidatorPort.java
        ├── ProgramacionValidatorPort.java
        └── DestinoValidatorPort.java
```

**`Reserva`** es un `record` de facto (inmutable, con `final` en todos los campos) construido con patrón Builder. Las invariantes se validan en el constructor:

```java
if (nroReser.length() != 8) throw new IllegalArgumentException(...);
if (fechaReser.isBefore(LocalDate.now())) throw new IllegalArgumentException(...);
```

**Puertos**: son interfaces que definen contratos sin implementación.

- `in/ReservaUseCase`: lo que la app ofrece a los adaptadores de entrada (REST, GraphQL, CLI, etc.).
- `out/*`: lo que la app necesita de los adaptadores de salida (BD, microservicios externos, cache, etc.).

#### 7.2.2 Application (orquestación)

```
application/
└── service/ReservaServiceImpl.java     # Implementa ReservaUseCase
```

`ReservaServiceImpl`:
- Anotado `@Service @Transactional`.
- Inyecta los **puertos de salida** por constructor.
- **NO inyecta** nada de JPA, Feign ni Spring Security directamente.
- Orquesta: valida referencias externas (`validarReferenciasExternas`) → persiste.

```java
@Override
public Reserva crearReserva(Reserva reserva) {
    if (reservaRepositoryPort.existe(reserva.getNroReser()))
        throw new BusinessException("Ya existe...");
    validarReferenciasExternas(reserva);
    return reservaRepositoryPort.guardar(reserva);
}
```

#### 7.2.3 Infrastructure (adaptadores)

```
infrastructure/
├── adapter/in/                     # ADAPTADORES DE ENTRADA
│   ├── controller/
│   │   ├── ReservaController.java # REST → llama a ReservaUseCase
│   │   └── AuthController.java    # Emisor de JWT (testing)
│   └── dto/
│       ├── ReservaRequestDTO.java # JSR-380 (@NotBlank, @FutureOrPresent)
│       ├── ReservaResponseDTO.java
│       └── ReservaMapper.java     # DTO ↔ Domain
│
├── adapter/out/                    # ADAPTADORES DE SALIDA
│   ├── persistence/
│   │   ├── entity/ReservaEntity.java     # JPA Entity
│   │   ├── repository/ReservaJpaRepository.java  # Spring Data
│   │   └── adapter/ReservaRepositoryAdapter.java # Implementa ReservaRepositoryPort
│   └── feign/                              # OpenFeign + Resilience4j
│       ├── ClienteFeignClient.java
│       ├── ClienteValidatorAdapter.java    # Implementa ClienteValidatorPort
│       ├── ProgramacionFeignClient.java
│       ├── ProgramacionValidatorAdapter.java
│       ├── DestinoFeignClient.java
│       ├── DestinoValidatorAdapter.java
│       └── fallback/FeignFallbackFactory.java
│
├── config/                         # Configuración técnica
│   ├── SecurityConfig.java         # HMAC SHA-256 JWT + RBAC
│   ├── JwtAuthConverter.java       # Mapea realm_access.roles → ROLE_*
│   └── OpenApiConfig.java
│
└── handler/GlobalExceptionHandler.java  # @RestControllerAdvice
```

**Regla de oro**: los adaptadores **implementan los puertos** del dominio. El dominio nunca conoce al adaptador.

```java
// ADAPTADOR
@Component
public class ReservaRepositoryAdapter implements ReservaRepositoryPort {
    private final ReservaJpaRepository jpa;
    public Reserva guardar(Reserva r) { return jpa.save(toEntity(r)); }
}
```

### 7.3 Flujo de una request POST /api/v1/reservas

```
1. ReservaController.crearReserva(@Valid ReservaRequestDTO)
   - @Valid dispara JSR-380 (longitudes, fecha no pasada)
   - @PreAuthorize("hasRole('ADMIN')") valida JWT+rol
2. ReservaMapper.toDomain(request)  →  Reserva (entidad de dominio)
3. reservaUseCase.crearReserva(reserva)
   ↓ ReservaServiceImpl
4. reservaRepositoryPort.existe(nro)
   ↓ ReservaRepositoryAdapter
   ↓ ReservaJpaRepository.existsById
   ↓ SELECT 1 FROM reserva WHERE nro_reser = ?
5. clienteValidatorPort.existeCliente(codCli)
   ↓ ClienteValidatorAdapter
   ↓ ClienteFeignClient.existe(codCli)
   ↓ Resilience4j: Circuit Breaker + Retry + TimeLimiter
   ↓ GET http://ms-cliente:8082/clientes/{codCli}
6. programacionValidatorPort.existeProgramacion(idProg)
7. destinoValidatorPort.existeDestino(codDest)
8. reservaRepositoryPort.guardar(reserva)
   ↓ INSERT INTO reserva (...)
9. ReservaResponseDTO.fromDomain(reserva)
10. ResponseEntity.status(201).body(dto)
```

---

## 8. Persistencia

### 8.1 Configuración JPA

```yaml
spring:
  jpa:
    hibernate:
      ddl-auto: none            # no tocar la BD (schema.sql lo hace)
    properties:
      hibernate:
        dialect: PostgreSQLDialect
        jdbc.batch_size: 20
        order_inserts: true
        order_updates: true
    open-in-view: false         # evitar lazy loading fuera de @Transactional
  sql:
    init:
      mode: always              # ejecutar schema.sql en cada arranque
      schema-locations: classpath:schema.sql
      continue-on-error: false
```

### 8.2 HikariCP

```yaml
spring:
  datasource:
    hikari:
      maximum-pool-size: 20
      minimum-idle: 5
      connection-timeout: 20000
      pool-name: ReservaHikariPool
      register-mbeans: true
```

### 8.3 Esquema

`ms-reserva/src/main/resources/schema.sql`:

```sql
CREATE TABLE reserva (
    nro_reser   CHAR(8)  PRIMARY KEY,
    fecha_reser DATE     NOT NULL,
    hora_reser  TIME     NOT NULL,
    cod_cli     CHAR(5)  NOT NULL,
    id_prog     INTEGER  NOT NULL,
    cod_dest    CHAR(4)  NOT NULL,
    CONSTRAINT chk_nro_reser_length CHECK (LENGTH(nro_reser) = 8),
    CONSTRAINT chk_cod_cli_length   CHECK (LENGTH(cod_cli)   = 5),
    CONSTRAINT chk_cod_dest_length  CHECK (LENGTH(cod_dest)  = 4),
    CONSTRAINT chk_id_prog_positive CHECK (id_prog > 0),
    CONSTRAINT chk_fecha_reser_no_pasada CHECK (fecha_reser >= CURRENT_DATE)
);

CREATE INDEX idx_fecha_cliente ON reserva (fecha_reser, cod_cli);
CREATE INDEX idx_prog_destino  ON reserva (id_prog, cod_dest);
CREATE INDEX idx_reserva_cod_cli ON reserva (cod_cli);

INSERT INTO reserva (...) VALUES (...);  -- 4 registros de prueba
```

**Inicialización**: Docker monta `schema.sql` en `/docker-entrypoint-initdb.d/01-schema.sql` (solo la primera vez, al crear el volumen). Además, Spring Boot lo re-ejecuta en cada arranque (`spring.sql.init.mode=always`). El `DROP TABLE IF EXISTS` al inicio lo hace idempotente.

### 8.4 Entidad JPA vs Modelo de Dominio

| Aspecto | `Reserva` (dominio) | `ReservaEntity` (JPA) |
|---|---|---|
| Paquete | `domain.model` | `infrastructure.adapter.out.persistence.entity` |
| Anotaciones | Ninguna (puro) | `@Entity`, `@Table`, `@Id`, `@Column` |
| Mutabilidad | Inmutable (final + Builder) | Mutable (setters) |
| Validaciones | En constructor | Ninguna (ya validado arriba) |
| Mapeo a BD | N/A | `@Column(name="nro_reser", length=8)` |

El adaptador convierte entre ambas:

```java
private Reserva toDomain(ReservaEntity e) {
    return Reserva.builder()
        .nroReser(e.getNroReser())
        ...
        .build();
}
```

---

## 9. Resiliencia: Resilience4j + Feign

### 9.1 Configuración

```yaml
resilience4j:
  circuitbreaker:
    instances:
      clienteService:
        sliding-window-size: 10
        minimum-number-of-calls: 5
        failure-rate-threshold: 50   # % de fallos para abrir
        wait-duration-in-open-state: 10s
        permitted-number-of-calls-in-half-open-state: 3
  retry:
    instances:
      clienteService:
        max-attempts: 2
        wait-duration: 1s
        exponential-backoff-multiplier: 2
        retry-exceptions:
          - java.io.IOException
          - java.util.concurrent.TimeoutException
  timelimiter:
    instances:
      clienteService:
        timeout-duration: 2s
```

### 9.2 Aplicación al Feign Client

```java
@FeignClient(
    name = "ms-cliente",
    fallbackFactory = FeignFallbackFactory.class
)
public interface ClienteFeignClient {
    @GetMapping("/clientes/{codCli}")
    boolean existe(@PathVariable String codCli);
}
```

`FeignFallbackFactory` retorna una respuesta por defecto (típicamente `false` o lanzar `ExternalServiceException`) si el circuit breaker está abierto o el retry agotado.

### 9.3 Estados del Circuit Breaker

```
       ┌──────┐   failure-rate >= 50%
       │CLOSED│ ───────────────────▶ ┌──────┐
       │      │ ◀──────────────────  │ OPEN │
       └───┬──┘   success (mitad)    └───┬──┘
           │                              │
           │                              │ wait-duration (10s)
           │                              ▼
           │                        ┌──────────┐
           │                        │HALF_OPEN │
           │                        │ (3 calls)│
           │                        └────┬─────┘
           │       success                  │
           └────────────────────────────  OPEN si falla
```

---

## 10. Observabilidad

### 10.1 Logging con MDC

```yaml
logging:
  pattern:
    console: "%d{yyyy-MM-dd HH:mm:ss.SSS} %5p [${spring.application.name},%X{traceId:-},%X{spanId:-}] %-40.40logger{39} : %m%n"
```

Ejemplo de log:
```
2026-06-15 12:00:00.123  INFO [ms-reserva,a1b2c3d4e5f6,d6e5f4a3b2c1] c.t.reserva.application.service.ReservaServiceImpl : Creando reserva con número: RES00005
```

- `${spring.application.name}`: qué MS generó el log.
- `%X{traceId}`: ID de traza distribuida (Zipkin) para correlacionar logs entre MS.
- `%X{spanId}`: span específico dentro de la traza.

### 10.2 Actuator

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info,metrics,prometheus,gateway
  endpoint:
    health:
      show-details: when_authorized
      probes:
        enabled: true   # liveness/readiness separados
```

| Endpoint | Propósito |
|---|---|
| `/actuator/health` | Estado del MS (UP/DOWN) + componentes |
| `/actuator/health/liveness` | K8s liveness probe |
| `/actuator/health/readiness` | K8s readiness probe |
| `/actuator/info` | Metadata de la app |
| `/actuator/metrics` | Métricas Micrometer |
| `/actuator/prometheus` | Métricas en formato Prometheus (scrape) |
| `/actuator/gateway` | (solo gateway) info de rutas |

### 10.3 Prometheus + Zipkin

- **Prometheus**: scrape `http://<ms>:<puerto>/actuator/prometheus` cada 15s.
- **Zipkin**: envía spans a `http://zipkin:9411/api/v2/spans` (configurado en Config Server; este proyecto no incluye el contenedor Zipkin, pero el cliente está listo).
- **Trazabilidad**: `management.tracing.sampling.probability: 1.0` → 100% de requests se trazan.

---

## 11. Seguridad: visión global

Ver [`SECURITY.md`](./SECURITY.md) para el detalle completo. Resumen:

```
┌────────────────────────────────────────────────────────────────┐
│                        CAPAS DE SEGURIDAD                      │
├────────────────────────────────────────────────────────────────┤
│  1. API Gateway:                                              │
│     - Rate Limiting (20 req/s/IP)                             │
│     - CORS                                                    │
├────────────────────────────────────────────────────────────────┤
│  2. ms-reserva SecurityConfig:                                │
│     - HMAC SHA-256 JWT validation                             │
│     - JwtAuthConverter: realm_access.roles → ROLE_*           │
│     - @PreAuthorize:                                          │
│         GET  /api/v1/reservas/** → hasAnyRole('USER','ADMIN') │
│         POST /api/v1/reservas/** → hasRole('ADMIN')           │
│         PUT  /api/v1/reservas/** → hasRole('ADMIN')           │
│         DELETE /api/v1/reservas/** → hasRole('ADMIN')         │
│     - Endpoints públicos: /actuator/health, /v3/api-docs,     │
│       /swagger-ui, /api/v1/auth/**                            │
├────────────────────────────────────────────────────────────────┤
│  3. Validación de entrada:                                    │
│     - DTO con JSR-380 (@NotBlank, @Size, @FutureOrPresent)    │
│     - ReservaRequestDTO: 8/5/4 caracteres, fecha >= hoy       │
├────────────────────────────────────────────────────────────────┤
│  4. Dominio (invariantes en el constructor):                   │
│     - Reserva: nro=8, codCli=5, codDest=4, fecha >= hoy       │
├────────────────────────────────────────────────────────────────┤
│  5. Base de datos (defensa en profundidad):                    │
│     - CHECK constraints en schema.sql                         │
├────────────────────────────────────────────────────────────────┤
│  6. GlobalExceptionHandler:                                   │
│     - 401: token inválido/expirado                            │
│     - 403: rol insuficiente                                   │
│     - 400: validación fallida                                 │
│     - 404: reserva no encontrada                              │
│     - 503: servicio externo (Feign) caído                      │
│     - 500: error inesperado                                   │
└────────────────────────────────────────────────────────────────┘
```

---

## 12. Decisiones de diseño (ADRs)

### ADR-001: Arquitectura hexagonal solo en ms-reserva

**Contexto**: los 4 MS tienen propósitos distintos. Solo `ms-reserva` tiene lógica de negocio compleja (validaciones, invariantes, puertos externos).
**Decisión**: aplicar hexagonal **solo** a `ms-reserva`. Config Server, Eureka y API Gateway son infraestructura y mantienen estructura tradicional Spring.
**Consecuencia**: claridad y separación de capas donde más importa; menor overhead donde no aporta.

### ADR-002: Config Server en modo `native` (no `git`)

**Contexto**: el proyecto se evalúa localmente con Docker.
**Decisión**: usar perfil `native` con archivos en `classpath:/config/`. Evita depender de un repo Git externo.
**Consecuencia**: más simple de levantar; cambios requieren recompilar.

### ADR-003: JWT con HMAC SHA-256 (no JWK)

**Contexto**: el examen requiere JWT pero no se especifica IdP.
**Decisión**: usar HMAC SHA-256 con clave compartida. `SecurityConfig` usa `NimbusJwtDecoder.withSecretKey()`. El formato del token es **idéntico** al de Keycloak (`realm_access.roles`), lo que permite migrar a JWK cambiando solo el `JwtDecoder` bean.
**Consecuencia**: testing sin servidor OAuth2; cambio a Keycloak = 1 archivo de config.

### ADR-004: Rate Limiting con Bucket4j in-memory

**Contexto**: el requisito pide 20 req/s por IP en el Gateway.
**Decisión**: `Bucket4j` con `ConcurrentHashMap` (1 bucket por IP).
**Consecuencia**: simple, single-node. Para producción multi-instancia, migrar a Redis Bucket4j.

### ADR-005: OpenFeign en vez de WebClient/RestTemplate

**Contexto**: ms-reserva debe consultar 3 MS externos.
**Decisión**: OpenFeign por su integración nativa con Spring Cloud, Resilience4j, Eureka (load balancing) y declarative HTTP.
**Consecuencia**: menos boilerplate; `FeignClient` interface = contrato.

### ADR-006: schema.sql embebido en ms-reserva

**Contexto**: cada MS es responsable de su esquema. La BD es externa (Postgres en Docker).
**Decisión**: el DDL vive en `ms-reserva/src/main/resources/schema.sql`. Spring Boot lo ejecuta en cada arranque con `continue-on-error: false` (en Config Server) y `continue-on-error: true` (en local con `schema-locations`).
**Consecuencia**: el esquema viaja con el código; reproducible.

### ADR-007: Persistencia separada del dominio

**Contexto**: el dominio debe ser puro, sin anotaciones JPA.
**Decisión**: `Reserva` (dominio) ↔ `ReservaEntity` (JPA) con `ReservaMapper` y `ReservaRepositoryAdapter`.
**Consecuencia**: el dominio se puede testear sin BD; cambiar de Postgres a Mongo = nuevo adapter.

### ADR-008: `ddl-auto: none` y DDL manual

**Contexto**: Hibernate ofrece `ddl-auto: update` que es tentador pero peligroso.
**Decisión**: DDL 100% manual en `schema.sql`. Hibernate solo lee mapeos.
**Consecuencia**: control total del esquema; ningún cambio accidental; reproducible.

### ADR-009: Fail-soft en Config Server

**Contexto**: si Config Server cae, no queremos tirar todo el sistema.
**Decisión**: `fail-fast=false` en `spring.config.import`. Si Config Server no responde, el MS arranca con config local.
**Consecuencia**: resiliencia; el sistema sigue funcionando (con config por defecto) si el Config Server está caído.

### ADR-010: StripPrefix=2 en API Gateway

**Contexto**: la ruta pública es `/api/v1/reservas/**` pero ms-reserva escucha en `/reservas/**`.
**Decisión**: `StripPrefix=2` quita `/api/v1` antes de reenviar.
**Consecuencia**: rutas públicas versionadas (`/api/v1`, `/api/v2`) sin tocar el MS.

---

## Apéndice: glosario

| Término | Significado |
|---|---|
| **ADR** | Architecture Decision Record |
| **CB** | Circuit Breaker (Resilience4j) |
| **CDN** | Content Delivery Network |
| **DTO** | Data Transfer Object |
| **DDL** | Data Definition Language (CREATE, ALTER, DROP) |
| **HMAC** | Hash-based Message Authentication Code |
| **HS256** | HMAC con SHA-256 |
| **JWK** | JSON Web Key (claves públicas de Keycloak) |
| **JWT** | JSON Web Token |
| **MDC** | Mapped Diagnostic Context (logging) |
| **MS** | Microservicio |
| **OIDC** | OpenID Connect |
| **RBAC** | Role-Based Access Control |
| **RBAC vs ABAC** | RBAC: por rol; ABAC: por atributos (más fino) |
| **TTL** | Time To Live |
