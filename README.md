# Sistema de Gestión de Transporte Terrestre

Arquitectura de microservicios con Spring Boot 3.x, Spring Cloud 2023.x, Java 17 y arquitectura Hexagonal.

## Servicios

| Servicio | Puerto | Descripción |
|----------|--------|-------------|
| `ms-lib-config-server` | 8888 | Config Server centralizado (modo native) |
| `ms-lib-registry-server` | 8761 | Eureka Server (Service Discovery) |
| `ms-lib-api-gateway` | 8080 | API Gateway reactivo con seguridad y rate limiting |
| `ms-reserva` | 8081 | Microservicio de Gestión de Reservas (Hexagonal) |

## Stack Tecnológico

- Java 17 + Spring Boot 3.2.5
- Spring Cloud 2023.0.1
- PostgreSQL 15 + JPA/Hibernate
- Spring Security + OAuth2 Resource Server (JWT - Keycloak)
- OpenFeign + Resilience4j (Circuit Breaker + Retry)
- Spring Cloud Gateway (WebFlux reactivo)
- Bucket4j (Rate Limiting Token Bucket)
- Micrometer + Prometheus + Zipkin
- SpringDoc OpenAPI (Swagger)
- Docker + Docker Compose

## Estructura del Proyecto

```
ExamenDAD2.1/
├── docker-compose.yml
├── ms-lib-config-server/         # Config Server
├── ms-lib-registry-server/       # Eureka Server
├── ms-lib-api-gateway/           # API Gateway
└── ms-reserva/                   # MS de Reservas (Hexagonal)
    ├── domain/                   # Capa de Dominio (puro)
    │   ├── model/                # Entidades inmutables
    │   ├── exception/            # Excepciones de negocio
    │   └── ports/                # Contratos (in/out)
    ├── application/              # Casos de uso
    └── infrastructure/           # Adaptadores
        ├── adapter/in/           # Controladores REST + DTOs
        ├── adapter/out/          # JPA + Feign Clients
        └── config/               # Security + OpenAPI
```

## Compilación y Ejecución

### Requisitos Previos

- Java 17+
- Maven 3.8+
- Docker + Docker Compose

### 1. Compilar todos los microservicios

```bash
# Desde la raíz del proyecto
cd ms-lib-config-server && mvn clean package -DskipTests && cd ..
cd ms-lib-registry-server && mvn clean package -DskipTests && cd ..
cd ms-lib-api-gateway && mvn clean package -DskipTests && cd ..
cd ms-reserva && mvn clean package -DskipTests && cd ..
```

### 2. Levantar la infraestructura con Docker Compose

```bash
docker-compose up -d
```

### 3. Verificar los servicios

- Eureka: http://localhost:8761 (user: `eurekaadmin` / pass: `eurekasecret2024`)
- Config Server: http://localhost:8888 (user: `configadmin` / pass: `configsecret2024`)
- API Gateway: http://localhost:8080
- MS Reserva Swagger: http://localhost:8081/swagger-ui.html

## Seguridad

### JWT (Keycloak/OAuth2)

- **Issuer**: `http://keycloak:8080/realms/transporte`
- **JWK Set URI**: `http://keycloak:8080/realms/transporte/protocol/openid-connect/certs`
- **Claim de roles**: `realm_access.roles` (formato Keycloak)

### RBAC en ms-reserva

| Endpoint | Roles |
|----------|-------|
| `GET /api/v1/reservas/**` | ROLE_USER, ROLE_ADMIN |
| `POST /api/v1/reservas/**` | ROLE_ADMIN |
| `PUT /api/v1/reservas/**` | ROLE_ADMIN |
| `DELETE /api/v1/reservas/**` | ROLE_ADMIN |

### Rate Limiting (API Gateway)

- **Algoritmo**: Token Bucket (Bucket4j)
- **Límite**: 20 req/s por IP
- **Headers**: `X-Rate-Limit-Limit`, `X-Rate-Limit-Remaining`, `X-Rate-Limit-Reset`

## Modelo de Datos (db_reserva)

```sql
CREATE TABLE reserva (
    nro_reser   CHAR(8)  PRIMARY KEY,
    fecha_reser DATE     NOT NULL,
    hora_reser  TIME     NOT NULL,
    cod_cli     CHAR(5)  NOT NULL,
    id_prog     INTEGER  NOT NULL,
    cod_dest    CHAR(4)  NOT NULL
);
```

Índices:
- `IDX_FECHA_CLIENTE` (fecha_reser, cod_cli)
- `IDX_PROG_DESTINO` (id_prog, cod_dest)

## Endpoints (ms-reserva)

| Método | Path | Descripción | Rol |
|--------|------|-------------|-----|
| GET | `/api/v1/reservas` | Listar todas | USER/ADMIN |
| GET | `/api/v1/reservas/{nro}` | Obtener por ID | USER/ADMIN |
| GET | `/api/v1/reservas/por-fecha?fecha=YYYY-MM-DD` | Por fecha | USER/ADMIN |
| GET | `/api/v1/reservas/por-cliente/{codCli}` | Por cliente | USER/ADMIN |
| POST | `/api/v1/reservas` | Crear | ADMIN |
| PUT | `/api/v1/reservas/{nro}` | Actualizar | ADMIN |
| DELETE | `/api/v1/reservas/{nro}` | Eliminar | ADMIN |
