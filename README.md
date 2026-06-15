# Sistema de Gestión de Transporte Terrestre

Arquitectura de **microservicios con Spring Boot 3.x, Spring Cloud 2023.x, Java 17 y arquitectura Hexagonal** para la gestión de reservas de transporte terrestre.

> **Documentación completa** (esta carpeta): `INSTALL.md` (instalación), `ARCHITECTURE.md` (diseño), `SECURITY.md` (seguridad), `API.md` (endpoints), `DEVELOPER.md` (decisiones técnicas), `TESTING.md` (cómo probar).

---

## 1. Servicios del sistema

| Servicio | Puerto | Rol |
|---|---|---|
| `ms-lib-config-server` | 8888 | Config Server centralizado (perfil `native`, lee de `classpath:/config/`) |
| `ms-lib-registry-server` | 8761 | Eureka Server (Service Discovery) |
| `ms-lib-api-gateway` | 8080 | API Gateway reactivo (WebFlux) + Rate Limiting + seguridad |
| `ms-reserva` | 8081 | Microservicio de Gestión de Reservas (Arquitectura Hexagonal) |
| `postgres` | 5432 | PostgreSQL 15 (DB `db_reserva`) |

Las direcciones internas (red Docker `transporte-net`):

- Config Server → `http://ms-lib-config-server:8888`
- Eureka Server → `http://ms-lib-registry-server:8761/eureka/`
- API Gateway → `http://ms-lib-api-gateway:8080`
- MS Reserva → `http://ms-reserva:8081`
- PostgreSQL → `postgres:5432`

---

## 2. Inicio rápido (para el profesor)

### 2.1 Requisitos

- **Java 17+**
- **Maven 3.8+**
- **Docker Desktop** (Docker Engine + Docker Compose v2)
- **8 GB de RAM** libres
- Puertos libres: `5432, 8080, 8081, 8761, 8888`

Ver guía completa en [`INSTALL.md`](./INSTALL.md).

### 2.2 Ejecución en 1 comando (Windows / PowerShell)

```powershell
.\start.ps1
```

El script `start.ps1`:

1. Verifica Docker, Java y Maven.
2. Compila los 4 microservicios (`mvn clean package -DskipTests`).
3. Levanta la infraestructura (`docker compose up -d`).
4. Espera a que los 4 servicios respondan `UP` en `/actuator/health`.
5. Muestra las URLs de acceso.

### 2.3 Ejecución manual

```bash
# 1) Compilar todo
cd ms-lib-config-server && mvn clean package -DskipTests && cd ..
cd ms-lib-registry-server && mvn clean package -DskipTests && cd ..
cd ms-lib-api-gateway && mvn clean package -DskipTests && cd ..
cd ms-reserva && mvn clean package -DskipTests && cd ..

# 2) Levantar
docker compose up -d

# 3) Ver logs
docker compose logs -f

# 4) Detener
docker compose down
```

### 2.4 URLs de acceso

| URL | Servicio | Credenciales |
|---|---|---|
| http://localhost:8761 | Eureka Dashboard | `eurekaadmin` / `eurekasecret2024` |
| http://localhost:8888 | Config Server | `configadmin` / `configsecret2024` |
| http://localhost:8080 | API Gateway | (pasa por JWT) |
| http://localhost:8081 | MS Reserva directo | (pasa por JWT) |
| http://localhost:8081/swagger-ui.html | Swagger UI | público |
| http://localhost:8081/actuator/health | Health Checks | público |

### 2.5 Probarlo en 30 segundos

```bash
# 1. Obtener un token JWT (endpoint público de testing)
curl http://localhost:8081/api/v1/auth/user-token

# 2. Listar reservas (pegar el access_token)
curl -H "Authorization: Bearer <TOKEN>" http://localhost:8080/api/v1/reservas
```

Ver guía paso a paso en [`TESTING.md`](./TESTING.md).

---

## 3. Stack tecnológico

- **Java 17** + **Spring Boot 3.2.5**
- **Spring Cloud 2023.0.1**: Config Server, Eureka, Gateway
- **PostgreSQL 15** + Spring Data JPA + Hibernate
- **Spring Security** + **OAuth2 Resource Server** (JWT HMAC / Keycloak-ready)
- **OpenFeign** + **Resilience4j** (Circuit Breaker + Retry + TimeLimiter)
- **Spring Cloud Gateway** (WebFlux reactivo)
- **Bucket4j** (Rate Limiting — Token Bucket algorithm)
- **Micrometer** + **Prometheus** + **Zipkin** (observabilidad)
- **SpringDoc OpenAPI** (Swagger UI)
- **Docker** + **Docker Compose** (orquestación)
- **Arquitectura Hexagonal** (Ports & Adapters) en `ms-reserva`

---

## 4. Estructura del proyecto

```
ExamenDAD2.1/
├── docker-compose.yml          # Orquestación de los 4 MS + Postgres
├── start.ps1                   # Script de build + deploy automatizado
├── README.md                   # Este archivo
├── INSTALL.md                  # Guía de instalación detallada
├── ARCHITECTURE.md             # Diseño y decisiones arquitectónicas
├── SECURITY.md                 # Seguridad, JWT, RBAC, Rate Limit
├── API.md                      # Documentación de endpoints
├── DEVELOPER.md                # Guía para desarrolladores
├── TESTING.md                  # Cómo probar el sistema end-to-end
├── CHANGELOG.md                # Historial de cambios
├── LICENSE                     # Licencia MIT
│
├── ms-lib-config-server/       # Config Server (Spring Cloud Config)
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── config/             # Configuraciones servidas (modo native)
│   │       ├── application.yml
│   │       └── ms-reserva.yml
│   └── pom.xml
│
├── ms-lib-registry-server/     # Eureka Server (Service Discovery)
│   ├── src/main/resources/application.yml
│   └── pom.xml
│
├── ms-lib-api-gateway/         # API Gateway reactivo (WebFlux)
│   ├── src/main/java/com/transporte/gateway/
│   │   ├── ApiGatewayApplication.java
│   │   ├── config/SecurityConfig.java
│   │   └── filter/RateLimitFilter.java     # Bucket4j
│   ├── src/main/resources/application.yml
│   └── pom.xml
│
└── ms-reserva/                 # Microservicio de Reservas (HEXAGONAL)
    ├── src/main/java/com/transporte/reserva/
    │   ├── ReservaApplication.java
    │   │
    │   ├── domain/                          # CAPA DE DOMINIO (pura, sin Spring)
    │   │   ├── model/Reserva.java           # Entidad inmutable + invariantes
    │   │   ├── exception/                   # Excepciones de negocio
    │   │   │   ├── BusinessException.java
    │   │   │   ├── ReservaNotFoundException.java
    │   │   │   └── ExternalServiceException.java
    │   │   └── ports/                       # Contratos (in/out)
    │   │       ├── in/ReservaUseCase.java
    │   │       └── out/
    │   │           ├── ReservaRepositoryPort.java
    │   │           ├── ClienteValidatorPort.java
    │   │           ├── ProgramacionValidatorPort.java
    │   │           └── DestinoValidatorPort.java
    │   │
    │   ├── application/                     # CASOS DE USO
    │   │   └── service/ReservaServiceImpl.java
    │   │
    │   └── infrastructure/                  # ADAPTADORES
    │       ├── adapter/in/                  # Entrada (REST)
    │       │   ├── controller/
    │       │   │   ├── ReservaController.java
    │       │   │   └── AuthController.java           # Emisor de JWT (testing)
    │       │   └── dto/
    │       │       ├── ReservaRequestDTO.java
    │       │       ├── ReservaResponseDTO.java
    │       │       └── ReservaMapper.java
    │       ├── adapter/out/                 # Salida (persistencia + Feign)
    │       │   ├── persistence/
    │       │   │   ├── entity/ReservaEntity.java
    │       │   │   ├── repository/ReservaJpaRepository.java
    │       │   │   └── adapter/ReservaRepositoryAdapter.java
    │       │   └── feign/                           # OpenFeign + Resilience4j
    │       │       ├── ClienteFeignClient.java
    │       │       ├── ProgramacionFeignClient.java
    │       │       ├── DestinoFeignClient.java
    │       │       ├── *ValidatorAdapter.java
    │       │       └── fallback/FeignFallbackFactory.java
    │       ├── config/                      # Configuración técnica
    │       │   ├── SecurityConfig.java
    │       │   ├── JwtAuthConverter.java
    │       │   └── OpenApiConfig.java
    │       └── handler/GlobalExceptionHandler.java
    ├── src/main/resources/
    │   ├── application.yml
    │   ├── application-dev.yml
    │   └── schema.sql                       # DDL + datos de prueba
    └── pom.xml
```

---

## 5. Características técnicas destacadas

### 5.1 Config Server (perfil `native`)
Lee los YAML de `classpath:/config/`. Protegido con HTTP Basic (`configadmin:configsecret2024`). Usado por Eureka, API Gateway y ms-reserva en arranque.

### 5.2 Eureka (Service Discovery)
- `register-with-eureka: false` y `fetch-registry: false` en el propio server.
- `lease-renewal-interval: 10s`, `lease-expiration: 30s`, `renewal-percent-threshold: 0.85`.
- Dashboard seguro (`eurekaadmin:eurekasecret2024`).

### 5.3 API Gateway
- **Spring Cloud Gateway (WebFlux)** reactivo.
- Rutas declaradas (`Path=/api/v1/reservas/**` → `lb://ms-reserva` con `StripPrefix=2`).
- **Rate Limiting con Bucket4j**: 20 req/s por IP, Token Bucket, devuelve 429 con headers `X-Rate-Limit-*` y `Retry-After`.
- CORS permisivo para `/**`.
- Health y métricas expuestas (`/actuator/health`, `/actuator/prometheus`).

### 5.4 ms-reserva (Arquitectura Hexagonal)
- **Domain**: entidad `Reserva` inmutable con `Builder`, invariantes (longitudes fijas, fecha no pasada) y excepciones de negocio.
- **Application**: `ReservaServiceImpl` orquesta puertos. Transaccional. Valida referencias externas antes de persistir.
- **Infrastructure**:
  - `RestController` con `@PreAuthorize` (RBAC a nivel de método).
  - **JPA**: `ReservaEntity`, `ReservaJpaRepository`, `ReservaRepositoryAdapter` (implementa el port).
  - **OpenFeign** con `Resilience4j`: `clienteService`, `programacionService`, `destinoService` con Circuit Breaker (`slidingWindow=10`, `failureRate=50%`), Retry (`maxAttempts=2`) y TimeLimiter (`2s`). Fallback con `FeignFallbackFactory`.
  - **Seguridad**: HMAC SHA-256 JWT (compatible con Keycloak), `JwtAuthConverter` mapea `realm_access.roles` → `ROLE_*`.
  - **Swagger/OpenAPI**: documentado automáticamente, UI en `/swagger-ui.html`.

### 5.5 Resiliencia y observabilidad
- **Resilience4j**: circuit breaker + retry + time limiter en los Feign clients.
- **Logging con MDC**: `${spring.application.name},%X{traceId},%X{spanId}`.
- **Actuator + Prometheus** en los 4 servicios.
- **Zipkin** preparado en Config Server (`management.zipkin.tracing.endpoint`).
- **Health checks** de Docker para Postgres, Config, Eureka, Gateway y ms-reserva.

### 5.6 Base de datos
- PostgreSQL 15 con esquema `reserva` (PK `nro_reser CHAR(8)`, checks de longitud y fecha no pasada).
- Índices: `IDX_FECHA_CLIENTE (fecha_reser, cod_cli)`, `IDX_PROG_DESTINO (id_prog, cod_dest)`, `IDX_RESERVA_COD_CLI`.
- 4 reservas de prueba insertadas por `schema.sql`.
- HikariCP pool: 20 conexiones máx, 5 mínimo.

---

## 6. Modelo de datos

```sql
CREATE TABLE reserva (
    nro_reser   CHAR(8)  PRIMARY KEY,
    fecha_reser DATE     NOT NULL,
    hora_reser  TIME     NOT NULL,
    cod_cli     CHAR(5)  NOT NULL,   -- FK lógica → ms-cliente
    id_prog     INTEGER  NOT NULL,   -- FK lógica → ms-programacion
    cod_dest    CHAR(4)  NOT NULL    -- FK lógica → ms-destino
);
```

Reglas de validación (defensa en profundidad):
- `nro_reser` exactamente 8 caracteres
- `cod_cli` exactamente 5 caracteres
- `cod_dest` exactamente 4 caracteres
- `id_prog > 0`
- `fecha_reser >= CURRENT_DATE`

---

## 7. Seguridad — resumen ejecutivo

| Aspecto | Implementación |
|---|---|
| **Autenticación** | OAuth2 Resource Server con JWT (HMAC SHA-256). Compatible con Keycloak vía JWK Set URI. |
| **Generación de tokens (testing)** | `POST /api/v1/auth/token` o `GET /api/v1/auth/{user\|admin}-token` (público, solo dev). |
| **RBAC** | `hasAnyRole('USER','ADMIN')` para GET, `hasRole('ADMIN')` para POST/PUT/DELETE. |
| **Service Discovery** | Eureka + credenciales en URL. |
| **Config Server** | HTTP Basic + `fail-fast=false` para resiliencia. |
| **API Gateway** | Rate Limiting 20 req/s/IP (Token Bucket) + CORS configurable. |
| **Persistencia** | HikariCP con TLS opcional. |
| **Manejo de errores** | `GlobalExceptionHandler` con respuestas JSON estructuradas. |

Ver [`SECURITY.md`](./SECURITY.md) para detalle completo (firma de tokens, claims, configuración, rotación de claves, etc.).

---

## 8. Endpoints (resumen)

| Método | Path | Rol | Descripción |
|---|---|---|---|
| POST | `/api/v1/auth/token` | público | Genera JWT (testing) |
| GET  | `/api/v1/auth/user-token` | público | JWT con `ROLE_USER` |
| GET  | `/api/v1/auth/admin-token` | público | JWT con `ROLE_ADMIN` |
| GET  | `/api/v1/reservas` | USER/ADMIN | Listar todas |
| GET  | `/api/v1/reservas/{nro}` | USER/ADMIN | Por número |
| GET  | `/api/v1/reservas/por-fecha?fecha=YYYY-MM-DD` | USER/ADMIN | Por fecha |
| GET  | `/api/v1/reservas/por-cliente/{codCli}` | USER/ADMIN | Por cliente |
| POST | `/api/v1/reservas` | ADMIN | Crear |
| PUT  | `/api/v1/reservas/{nro}` | ADMIN | Actualizar |
| DELETE | `/api/v1/reservas/{nro}` | ADMIN | Eliminar |

Documentación interactiva: **http://localhost:8081/swagger-ui.html**

Ver [`API.md`](./API.md) para detalle (payloads, ejemplos curl, códigos de error).

---

## 9. Comandos útiles

```bash
# Ver estado de los contenedores
docker compose ps

# Ver logs en vivo
docker compose logs -f ms-reserva

# Reiniciar un servicio
docker compose restart ms-reserva

# Re-compilar un microservicio
cd ms-reserva && mvn clean package -DskipTests

# Acceder a PostgreSQL
docker exec -it transporte-postgres psql -U reserva_user -d db_reserva

# Listar reservas
docker exec -it transporte-postgres psql -U reserva_user -d db_reserva -c "SELECT * FROM reserva;"

# Detener todo y borrar volúmenes
docker compose down -v
```

---

## 10. Solución de problemas

| Problema | Solución |
|---|---|
| `port is already allocated` | Liberar el puerto o cambiar el mapeo en `docker-compose.yml`. |
| Microservicio no se registra en Eureka | Esperar 30-60s; revisar `docker compose logs ms-lib-registry-server`. |
| ms-reserva no arranca con error de DB | Verificar que `postgres` esté `healthy`: `docker compose ps`. |
| 401 al consumir `/api/v1/reservas` | Falta token JWT o expirado. Obtener uno nuevo en `/api/v1/auth/user-token`. |
| 403 al hacer POST/PUT/DELETE | El token no tiene `ROLE_ADMIN`. Usar `/api/v1/auth/admin-token`. |
| 429 Too Many Requests | Rate limit del Gateway (20 req/s/IP). Reducir la velocidad o esperar 1s. |
| Docker se queda sin espacio | `docker system prune -a --volumes`. |

Para problemas detallados ver [`INSTALL.md` § Solución de problemas](./INSTALL.md#solución-de-problemas).

---

## 11. Licencia

MIT — ver [`LICENSE`](./LICENSE).
