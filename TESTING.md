# TESTING.md — Guía de pruebas end-to-end

> Esta guía explica **cómo probar el sistema completo** una vez levantado, incluyendo escenarios de éxito, errores esperados, y verificación de cada requisito funcional y no funcional.

---

## Índice

1. [Pre-requisitos](#1-pre-requisitos)
2. [Smoke tests (5 minutos)](#2-smoke-tests-5-minutos)
3. [Tests funcionales por endpoint](#3-tests-funcionales-por-endpoint)
4. [Tests de seguridad](#4-tests-de-seguridad)
5. [Tests de resiliencia](#5-tests-de-resiliencia)
6. [Tests de base de datos](#6-tests-de-base-de-datos)
7. [Tests de observabilidad](#7-tests-de-observabilidad)
8. [Checklist de aceptación final](#8-checklist-de-aceptación-final)

---

## 1. Pre-requisitos

- Sistema levantado (`docker compose ps` muestra todos los servicios `UP`).
- `curl`, `jq` (o PowerShell) disponibles.
- Token JWT obtenido (ver [`API.md` § 7.1](./API.md#71-obtener-un-token)).

```bash
# Verificación rápida
docker compose ps
curl http://localhost:8081/actuator/health
```

---

## 2. Smoke tests (5 minutos)

Ejecuta este bloque para verificar que **todo lo crítico** funciona:

```bash
# === 1. Health checks de los 4 MS ===
echo "Config Server:"  && curl -s http://localhost:8888/actuator/health
echo
echo "Eureka:"         && curl -s http://localhost:8761/actuator/health
echo
echo "API Gateway:"    && curl -s http://localhost:8080/actuator/health
echo
echo "MS Reserva:"     && curl -s http://localhost:8081/actuator/health

# === 2. Token + listado ===
TOKEN=$(curl -s http://localhost:8081/api/v1/auth/user-token | jq -r .access_token)
echo "Token (primeros 50 chars): ${TOKEN:0:50}..."

# === 3. Listar reservas con token ===
echo "=== Listado de reservas ==="
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/reservas | jq .

# === 4. Eureka: ver instancias registradas ===
curl -s -u eurekaadmin:eurekasecret2024 \
  http://localhost:8761/eureka/apps | head -50

# === 5. Swagger accesible ===
echo "Swagger HTTP code:"
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:8081/swagger-ui.html
```

**Esperado**:
- Todos los `/actuator/health` → `{"status":"UP"}`.
- Listado devuelve al menos 4 reservas (las del `schema.sql`).
- Eureka muestra `MS-RESERVA`, `MS-LIB-API-GATEWAY` (no necesariamente el server ni el config server).
- Swagger retorna 200.

---

## 3. Tests funcionales por endpoint

### 3.1 GET /api/v1/reservas — listar todas

```bash
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/reservas
```

**Esperado** (al menos 4 reservas con datos del `schema.sql`):
```json
[
  {
    "nroReser": "RES00001",
    "fechaReser": "2026-06-16",
    "horaReser": "08:00:00",
    "codCli": "C0001",
    "idProg": 1,
    "codDest": "D001"
  },
  ...
]
```

### 3.2 GET /api/v1/reservas/{nro} — por número

```bash
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/reservas/RES00001
```

**Esperado**: 200 con la reserva `RES00001`.

```bash
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/reservas/RES99999
```

**Esperado**: 404 con cuerpo de error.

### 3.3 GET /api/v1/reservas/por-fecha — por fecha

```bash
# Ajustar la fecha según cuándo se creó schema.sql (CURRENT_DATE + 1 day)
TOMORROW=$(date -d "tomorrow" +%Y-%m-%d)
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8080/api/v1/reservas/por-fecha?fecha=$TOMORROW"
```

**Esperado** (Windows PowerShell):
```powershell
$tomorrow = (Get-Date).AddDays(1).ToString("yyyy-MM-dd")
Invoke-RestMethod -Headers $headers "http://localhost:8080/api/v1/reservas/por-fecha?fecha=$tomorrow"
```

### 3.4 GET /api/v1/reservas/por-cliente/{codCli} — por cliente

```bash
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/reservas/por-cliente/C0001
```

**Esperado**: 200 con 2 reservas (`RES00001` y `RES00003` del seed).

### 3.5 POST /api/v1/reservas — crear (ADMIN)

```bash
ADMIN_TOKEN=$(curl -s http://localhost:8081/api/v1/auth/admin-token | jq -r .access_token)

curl -X POST http://localhost:8080/api/v1/reservas \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "nroReser": "RES00010",
    "fechaReser": "2026-07-15",
    "horaReser": "10:00:00",
    "codCli": "C0001",
    "idProg": 1,
    "codDest": "D001"
  }'
```

**Esperado**: 201 con la reserva creada.

### 3.6 PUT /api/v1/reservas/{nro} — actualizar (ADMIN)

```bash
curl -X PUT http://localhost:8080/api/v1/reservas/RES00010 \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "nroReser": "RES00010",
    "fechaReser": "2026-07-20",
    "horaReser": "12:00:00",
    "codCli": "C0002",
    "idProg": 2,
    "codDest": "D002"
  }'
```

**Esperado**: 200 con la reserva actualizada.

### 3.7 DELETE /api/v1/reservas/{nro} — eliminar (ADMIN)

```bash
curl -X DELETE -H "Authorization: Bearer $ADMIN_TOKEN" \
  http://localhost:8080/api/v1/reservas/RES00010 -i
```

**Esperado**: 204 No Content.

### 3.8 Validación de datos (casos negativos)

```bash
# nroReser con longitud incorrecta
curl -X POST http://localhost:8080/api/v1/reservas \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "nroReser": "CORT",
    "fechaReser": "2026-07-15",
    "horaReser": "10:00:00",
    "codCli": "C0001",
    "idProg": 1,
    "codDest": "D001"
  }'
```

**Esperado**: 400 con detalle del campo.

```bash
# Fecha en el pasado
curl -X POST http://localhost:8080/api/v1/reservas \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "nroReser": "RES99999",
    "fechaReser": "2020-01-01",
    "horaReser": "10:00:00",
    "codCli": "C0001",
    "idProg": 1,
    "codDest": "D001"
  }'
```

**Esperado**: 400 (validación `@FutureOrPresent`).

---

## 4. Tests de seguridad

### 4.1 Sin token → 401

```bash
curl -i http://localhost:8080/api/v1/reservas
```

**Esperado**:
```http
HTTP/1.1 401 Unauthorized
{"timestamp":"...","status":401,"error":"Unauthorized","message":"Token JWT inválido o expirado"}
```

### 4.2 Token inválido → 401

```bash
curl -i -H "Authorization: Bearer token-falso" http://localhost:8080/api/v1/reservas
```

**Esperado**: 401.

### 4.3 USER intentando POST → 403

```bash
USER_TOKEN=$(curl -s http://localhost:8081/api/v1/auth/user-token | jq -r .access_token)

curl -i -X POST http://localhost:8080/api/v1/reservas \
  -H "Authorization: Bearer $USER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{ ... }'
```

**Esperado**: 403 con cuerpo JSON de Forbidden.

### 4.4 ADMIN puede POST → 201

Ver § 3.5.

### 4.5 Verificar headers de seguridad

```bash
# El Gateway agrega X-Service-Name
curl -i -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/reservas | grep -i "x-"
```

**Esperado**:
```
X-Rate-Limit-Limit: 20
X-Rate-Limit-Remaining: 19
X-Service-Name: ms-reserva
```

### 4.6 RBAC por método

| Test | USER | ADMIN |
|---|---|---|
| `GET /reservas` | ✅ 200 | ✅ 200 |
| `GET /reservas/RES00001` | ✅ 200 | ✅ 200 |
| `POST /reservas` | ❌ 403 | ✅ 201 |
| `PUT /reservas/RES00001` | ❌ 403 | ✅ 200 |
| `DELETE /reservas/RES00001` | ❌ 403 | ✅ 204 |

---

## 5. Tests de resiliencia

### 5.1 Rate limiting (429)

```bash
# Hacer 25 requests rápidas desde la misma IP
for i in {1..25}; do
  curl -s -o /dev/null -w "Req $i: HTTP %{http_code}\n" \
    -H "Authorization: Bearer $TOKEN" \
    http://localhost:8080/api/v1/reservas
done
```

**Esperado**: las primeras 20 → 200, las siguientes 5 → 429.

```bash
# Ver headers del 429
curl -i -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/api/v1/reservas 2>&1 | grep -i "retry\|x-rate"
```

### 5.2 Circuit breaker con servicio externo caído

```bash
# 1. Apuntar ms-reserva a un host inexistente
# (requiere reinicio con variable)
docker compose stop ms-reserva
# 2. Reconfigurar (en compose): EUREKA_HOST=host-inexistente
# 3. Levantar y observar logs
docker compose up -d ms-reserva
docker compose logs -f ms-reserva | grep -i "circuit\|fallback"
```

**Esperado**: el Feign Client no rompe la app; usa el fallback (`FeignFallbackFactory`).

### 5.3 Fail-fast=false en Config Server

```bash
# 1. Apagar Config Server
docker compose stop ms-lib-config-server

# 2. Verificar que ms-reserva sigue UP (con config local)
docker compose ps ms-reserva
curl http://localhost:8081/actuator/health
```

**Esperado**: ms-reserva continúa `UP` con su config local de `application.yml`.

### 5.4 Health checks de Docker

```bash
docker compose ps
```

**Esperado**: todos `Up (healthy)`. Si alguno está `Up (health: starting)`, esperar 30s.

### 5.5 Eureka: instance removal

```bash
# 1. Apagar ms-reserva
docker compose stop ms-reserva

# 2. Esperar 30s (lease-expiration)

# 3. Ver Eureka dashboard
# http://localhost:8761
# MS-RESERVA ya no aparece

# 4. Levantar de nuevo
docker compose start ms-reserva

# 5. Esperar 30s → reaparece en Eureka
```

---

## 6. Tests de base de datos

### 6.1 Conectarse a Postgres

```bash
docker exec -it transporte-postgres \
  psql -U reserva_user -d db_reserva
```

### 6.2 Verificar esquema

```sql
-- Listar tablas
\dt

-- Describir tabla reserva
\d reserva

-- Ver índices
\di reserva*
```

**Esperado**:
- Tabla `reserva` existe.
- PK `pk_reserva` en `nro_reser`.
- Índices: `idx_fecha_cliente`, `idx_prog_destino`, `idx_reserva_cod_cli`.

### 6.3 Verificar datos de prueba

```sql
SELECT * FROM reserva;
```

**Esperado**: 4 reservas (`RES00001` a `RES00004`) con fechas en el futuro relativo al día de creación.

### 6.4 Probar CHECK constraints

```sql
-- Debe fallar: nro_reser con longitud incorrecta
INSERT INTO reserva VALUES ('CORT', CURRENT_DATE, '08:00:00', 'C0001', 1, 'D001');
-- ERROR: new row for relation "reserva" violates check constraint "chk_nro_reser_length"

-- Debe fallar: fecha en el pasado
INSERT INTO reserva VALUES ('RES99999', '2020-01-01', '08:00:00', 'C0001', 1, 'D001');
-- ERROR: violates check constraint "chk_fecha_reser_no_pasada"
```

### 6.5 Probar rendimiento de índices

```sql
-- Usar EXPLAIN ANALYZE
EXPLAIN ANALYZE SELECT * FROM reserva WHERE fecha_reser = '2026-06-16' AND cod_cli = 'C0001';
-- Debe usar idx_fecha_cliente (Index Scan)
```

---

## 7. Tests de observabilidad

### 7.1 Verificar endpoints de Actuator

```bash
# Health
curl http://localhost:8081/actuator/health | jq .

# Info
curl http://localhost:8081/actuator/info | jq .

# Metrics (lista)
curl http://localhost:8081/actuator/metrics | jq '.names[]' | head -20

# Métrica específica
curl http://localhost:8081/actuator/metrics/http.server.requests | jq .

# Prometheus
curl http://localhost:8081/actuator/prometheus | head -30
```

### 7.2 Verificar logging con MDC

```bash
docker compose logs ms-reserva | head -20
```

**Esperado**: cada línea tiene formato `[ms-reserva,traceId,spanId]`.

### 7.3 Verificar Eureka (métricas de instancias)

```bash
# Vista XML
curl -u eurekaadmin:eurekasecret2024 http://localhost:8761/eureka/apps | head -50

# Vista JSON (si habilitada)
curl -u eurekaadmin:eurekasecret2024 -H "Accept: application/json" \
  http://localhost:8761/eureka/apps | jq .
```

### 7.4 Verificar Swagger / OpenAPI

```bash
# OpenAPI JSON
curl http://localhost:8081/v3/api-docs | jq '.info.title, .info.version'

# Swagger UI HTML
curl -s http://localhost:8081/swagger-ui.html | grep -i "swagger"
```

**Esperado**:
- JSON: `title: "MS Reserva API"`, `version: "1.0.0"`.
- HTML: contiene "Swagger UI".

---

## 8. Checklist de aceptación final

> Esta lista la usa el evaluador para verificar que **todo** funciona.

### 8.1 Despliegue

- [ ] `docker compose ps` muestra los 5 contenedores `Up (healthy)`.
- [ ] `./start.ps1` termina sin errores y muestra "SISTEMA LEVANTADO EXITOSAMENTE".
- [ ] Los JAR se compilaron en `*/target/*.jar` antes de levantar.
- [ ] El volumen `transporte_postgres_data` se creó.

### 8.2 Infraestructura

- [ ] Eureka (http://localhost:8761) accesible con credenciales y muestra al menos `MS-RESERVA` y `MS-LIB-API-GATEWAY`.
- [ ] Config Server (http://localhost:8888) responde con `configadmin/configsecret2024`.
- [ ] Swagger UI (http://localhost:8081/swagger-ui.html) muestra los endpoints.

### 8.3 Seguridad

- [ ] Sin token → 401.
- [ ] Token con `ROLE_USER` en POST → 403.
- [ ] Token con `ROLE_ADMIN` en POST → 201.
- [ ] Token expirado → 401.
- [ ] Endpoint de token `/api/v1/auth/admin-token` devuelve JWT con `ROLE_ADMIN` y `ROLE_USER`.
- [ ] Validación de longitud en `nroReser`, `codCli`, `codDest` funciona (rechaza valores fuera de rango).
- [ ] Validación de fecha `>= hoy` funciona (rechaza fechas pasadas).

### 8.4 Funcionalidad

- [ ] GET lista todas las reservas (≥ 4 del seed).
- [ ] GET por número devuelve reserva o 404.
- [ ] GET por fecha devuelve las reservas de esa fecha.
- [ ] GET por cliente devuelve las reservas de ese cliente.
- [ ] POST crea reserva.
- [ ] PUT actualiza reserva.
- [ ] DELETE elimina reserva (verificar con GET que ya no existe).

### 8.5 Resiliencia

- [ ] Rate limit devuelve 429 al exceder 20 req/s/IP.
- [ ] Headers `X-Rate-Limit-*` presentes en cada respuesta del Gateway.
- [ ] Apagar Config Server no tira ms-reserva (sigue UP).
- [ ] Apagar Eureka: el Gateway devuelve 503 (no encuentra instancia) o sigue funcionando en cache.

### 8.6 Base de datos

- [ ] Tabla `reserva` existe con esquema correcto.
- [ ] 3 índices compuestos presentes.
- [ ] 4 reservas de prueba insertadas.
- [ ] CHECK constraints activos (probados con INSERTs inválidos).

### 8.7 Observabilidad

- [ ] `/actuator/health` responde `UP` en los 4 MS.
- [ ] `/actuator/prometheus` expone métricas.
- [ ] Logs con formato MDC (`[ms-reserva,traceId,spanId]`).
- [ ] Swagger UI accesible sin token.

### 8.8 Documentación

- [ ] `README.md` claro y ejecutable.
- [ ] `INSTALL.md` permite levantar el sistema desde cero.
- [ ] `ARCHITECTURE.md` explica el diseño.
- [ ] `SECURITY.md` cubre JWT, RBAC, rate limit, Keycloak.
- [ ] `API.md` documenta todos los endpoints.
- [ ] `DEVELOPER.md` permite extender el proyecto.
- [ ] `TESTING.md` (este archivo) guía las pruebas.

---

## Apéndice: comandos rápidos de diagnóstico

```bash
# Estado general
docker compose ps

# Logs en vivo
docker compose logs -f

# Reiniciar un servicio
docker compose restart ms-reserva

# Re-compilar y desplegar
mvn -pl ms-reserva clean package -DskipTests
docker compose up -d --build ms-reserva

# Limpiar todo
docker compose down -v
docker system prune -a

# Inspeccionar red Docker
docker network inspect transporte-net

# Ver uso de recursos
docker stats

# Ejecutar un comando dentro de un contenedor
docker exec -it ms-reserva sh
docker exec -it transporte-postgres psql -U reserva_user -d db_reserva
```
