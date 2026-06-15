# API.md — Documentación de endpoints

> Documentación completa de la API REST expuesta por `ms-reserva` (vía API Gateway en :8080 o directo en :8081).
> **OpenAPI interactiva**: http://localhost:8081/swagger-ui.html (generada automáticamente por SpringDoc).

---

## Índice

1. [Información general](#1-información-general)
2. [Autenticación](#2-autenticación)
3. [Endpoints de auth (testing)](#3-endpoints-de-auth-testing)
4. [Endpoints de reservas](#4-endpoints-de-reservas)
5. [Modelo de datos (DTOs)](#5-modelo-de-datos-dtos)
6. [Códigos de error](#6-códigos-de-error)
7. [Ejemplos con curl / PowerShell](#7-ejemplos-con-curl--powershell)
8. [Colección Postman / Insomnia](#8-colección-postman--insomnia)

---

## 1. Información general

| Atributo | Valor |
|---|---|
| **Base URL (vía Gateway)** | `http://localhost:8080` |
| **Base URL (directo)** | `http://localhost:8081` |
| **Versión** | `v1` (prefijo `/api/v1`) |
| **Content-Type** | `application/json` |
| **Autenticación** | `Authorization: Bearer <jwt>` (excepto endpoints públicos) |
| **CORS** | `*` (configurable en API Gateway) |
| **Rate Limit** | 20 req/s por IP (Bucket4j en Gateway) |
| **Documentación OpenAPI** | http://localhost:8081/v3/api-docs |
| **Swagger UI** | http://localhost:8081/swagger-ui.html |

---

## 2. Autenticación

Todas las requests a `/api/v1/reservas/**` requieren un **JWT** en el header `Authorization`:

```http
Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJhZG1pbiI...
```

Sin token o con token inválido → **401 Unauthorized**.
Con token válido pero rol insuficiente → **403 Forbidden**.

Ver [`SECURITY.md`](./SECURITY.md) para detalle de la firma, claims y rotación.

---

## 3. Endpoints de auth (testing)

> ⚠️ **Solo para desarrollo/testing**. En producción, eliminar o proteger con `@Profile("dev")`.

### 3.1 `GET /api/v1/auth/user-token`

Genera un token JWT con rol `ROLE_USER`.

**Request**: sin body.

**Response 200**:
```json
{
  "access_token": "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ1c2VyIiwicHJlZmVycmVkX3VzZXJuYW1lIjoidXNlciIsInJlYWxtX2FjY2VzcyI6eyJyb2xlcyI6WyJST0xFX1VTRVIiXX0...",
  "token_type": "Bearer",
  "expires_in": 86400,
  "username": "user",
  "roles": ["ROLE_USER"]
}
```

### 3.2 `GET /api/v1/auth/admin-token`

Genera un token JWT con roles `ROLE_ADMIN` y `ROLE_USER`.

**Response 200**:
```json
{
  "access_token": "eyJhbGciOiJIUzI1NiJ9...",
  "token_type": "Bearer",
  "expires_in": 86400,
  "username": "admin",
  "roles": ["ROLE_ADMIN", "ROLE_USER"]
}
```

### 3.3 `POST /api/v1/auth/token`

Genera un token con username y roles arbitrarios.

**Request**:
```http
POST /api/v1/auth/token
Content-Type: application/json

{
  "username": "operador1",
  "roles": ["ROLE_USER", "ROLE_OPERATOR"]
}
```

**Response 200**:
```json
{
  "access_token": "eyJhbGciOiJIUzI1NiJ9...",
  "token_type": "Bearer",
  "expires_in": 86400,
  "username": "operador1",
  "roles": ["ROLE_USER", "ROLE_OPERATOR"]
}
```

---

## 4. Endpoints de reservas

### 4.1 `GET /api/v1/reservas`

Lista todas las reservas.

**Auth**: USER o ADMIN.

**Request**: sin parámetros.

**Response 200**:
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
  {
    "nroReser": "RES00002",
    "fechaReser": "2026-06-17",
    "horaReser": "10:30:00",
    "codCli": "C0002",
    "idProg": 2,
    "codDest": "D002"
  }
]
```

---

### 4.2 `GET /api/v1/reservas/{nroReser}`

Obtiene una reserva por su número.

**Auth**: USER o ADMIN.

**Parámetros**:
| Nombre | Tipo | Ubicación | Descripción |
|---|---|---|---|
| `nroReser` | string (8 chars) | path | Número de reserva |

**Response 200**:
```json
{
  "nroReser": "RES00001",
  "fechaReser": "2026-06-16",
  "horaReser": "08:00:00",
  "codCli": "C0001",
  "idProg": 1,
  "codDest": "D001"
}
```

**Response 404**:
```json
{
  "timestamp": "2026-06-15T12:00:00Z",
  "status": 404,
  "error": "Not Found",
  "message": "Reserva no encontrada: RES99999"
}
```

---

### 4.3 `GET /api/v1/reservas/por-fecha?fecha={YYYY-MM-DD}`

Lista reservas por fecha exacta.

**Auth**: USER o ADMIN.

**Parámetros**:
| Nombre | Tipo | Ubicación | Descripción |
|---|---|---|---|
| `fecha` | date (ISO) | query | Fecha en formato `yyyy-MM-dd` |

**Ejemplo**: `GET /api/v1/reservas/por-fecha?fecha=2026-06-16`

**Response 200**:
```json
[
  {
    "nroReser": "RES00001",
    "fechaReser": "2026-06-16",
    "horaReser": "08:00:00",
    "codCli": "C0001",
    "idProg": 1,
    "codDest": "D001"
  }
]
```

---

### 4.4 `GET /api/v1/reservas/por-cliente/{codCli}`

Lista reservas de un cliente.

**Auth**: USER o ADMIN.

**Parámetros**:
| Nombre | Tipo | Ubicación | Descripción |
|---|---|---|---|
| `codCli` | string (5 chars) | path | Código del cliente |

**Ejemplo**: `GET /api/v1/reservas/por-cliente/C0001`

**Response 200**:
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
  {
    "nroReser": "RES00003",
    "fechaReser": "2026-06-18",
    "horaReser": "14:00:00",
    "codCli": "C0001",
    "idProg": 1,
    "codDest": "D003"
  }
]
```

---

### 4.5 `POST /api/v1/reservas`

Crea una nueva reserva.

**Auth**: ADMIN.

**Request**:
```http
POST /api/v1/reservas
Content-Type: application/json
Authorization: Bearer <admin-token>

{
  "nroReser": "RES00010",
  "fechaReser": "2026-07-01",
  "horaReser": "09:00:00",
  "codCli": "C0001",
  "idProg": 1,
  "codDest": "D001"
}
```

**Validaciones** (todas deben cumplirse):

| Campo | Regla |
|---|---|
| `nroReser` | obligatorio, exactamente 8 caracteres |
| `fechaReser` | obligatorio, formato `yyyy-MM-dd`, no puede ser en el pasado |
| `horaReser` | obligatorio, formato `HH:mm:ss` |
| `codCli` | obligatorio, exactamente 5 caracteres, debe existir en `ms-cliente` |
| `idProg` | obligatorio, entero positivo, debe existir en `ms-programacion` |
| `codDest` | obligatorio, exactamente 4 caracteres, debe existir en `ms-destino` |

**Response 201 Created**:
```json
{
  "nroReser": "RES00010",
  "fechaReser": "2026-07-01",
  "horaReser": "09:00:00",
  "codCli": "C0001",
  "idProg": 1,
  "codDest": "D001"
}
```

**Response 400 (validación)**:
```json
{
  "timestamp": "2026-06-15T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Errores de validación en los datos de entrada",
  "errors": {
    "nroReser": "El número de reserva debe tener exactamente 8 caracteres"
  }
}
```

**Response 400 (negocio)**:
```json
{
  "timestamp": "2026-06-15T12:00:00Z",
  "status": 400,
  "error": "Business Rule Violation",
  "message": "El cliente con código C0001 no existe"
}
```

**Response 403 (sin rol ADMIN)**:
```json
{
  "timestamp": "2026-06-15T12:00:00Z",
  "status": 403,
  "error": "Forbidden",
  "message": "No tiene permisos suficientes para acceder a este recurso"
}
```

---

### 4.6 `PUT /api/v1/reservas/{nroReser}`

Actualiza una reserva existente.

**Auth**: ADMIN.

**Parámetros**:
| Nombre | Tipo | Ubicación | Descripción |
|---|---|---|---|
| `nroReser` | string (8 chars) | path | Número de reserva a actualizar |

**Request** (mismo body que POST):
```http
PUT /api/v1/reservas/RES00010
Content-Type: application/json
Authorization: Bearer <admin-token>

{
  "nroReser": "RES00010",
  "fechaReser": "2026-07-15",
  "horaReser": "11:00:00",
  "codCli": "C0002",
  "idProg": 2,
  "codDest": "D002"
}
```

**Response 200**: reserva actualizada.
**Response 404**: si `nroReser` no existe.

---

### 4.7 `DELETE /api/v1/reservas/{nroReser}`

Elimina una reserva.

**Auth**: ADMIN.

**Parámetros**:
| Nombre | Tipo | Ubicación | Descripción |
|---|---|---|---|
| `nroReser` | string (8 chars) | path | Número de reserva |

**Response 204 No Content** (sin body).
**Response 404**: si no existe.

---

## 5. Modelo de datos (DTOs)

### 5.1 `ReservaRequestDTO`

```typescript
interface ReservaRequestDTO {
  nroReser: string;       // 8 chars, único
  fechaReser: string;     // ISO date (yyyy-MM-dd), >= hoy
  horaReser: string;      // ISO time (HH:mm:ss)
  codCli: string;         // 5 chars, debe existir
  idProg: number;         // > 0, debe existir
  codDest: string;        // 4 chars, debe existir
}
```

### 5.2 `ReservaResponseDTO`

```typescript
interface ReservaResponseDTO {
  nroReser: string;
  fechaReser: string;
  horaReser: string;
  codCli: string;
  idProg: number;
  codDest: string;
}
```

### 5.3 `TokenResponse`

```typescript
interface TokenResponse {
  access_token: string;
  token_type: "Bearer";
  expires_in: number;     // segundos
  username: string;
  roles: string[];        // ["ROLE_USER", "ROLE_ADMIN", ...]
}
```

### 5.4 `ErrorResponse`

```typescript
interface ErrorResponse {
  timestamp: string;      // ISO 8601
  status: number;         // HTTP status
  error: string;          // "Not Found", "Forbidden", etc.
  message: string;        // descripción
  errors?: { [field: string]: string };  // solo en validación
}
```

---

## 6. Códigos de error

| HTTP | Cuándo | Cuerpo |
|---|---|---|
| **200** | OK | Recurso(s) solicitado(s) |
| **201** | Creado | Recurso recién creado |
| **204** | Eliminado | (sin cuerpo) |
| **400** | Validación fallida o regla de negocio | `ErrorResponse` con detalle |
| **401** | Token JWT ausente/inválido/expirado | `{ "status": 401, "error": "Unauthorized", ... }` |
| **403** | Rol insuficiente (USER intentando POST) | `{ "status": 403, "error": "Forbidden", ... }` |
| **404** | Reserva no encontrada | `{ "status": 404, "error": "Not Found", ... }` |
| **429** | Rate limit excedido (> 20 req/s/IP) | Headers `X-Rate-Limit-*` y `Retry-After` |
| **500** | Error inesperado del servidor | `{ "status": 500, "error": "Internal Server Error", ... }` (mensaje genérico) |
| **503** | Servicio externo (Feign) caído | `{ "status": 503, "error": "Service Unavailable", ... }` |

---

## 7. Ejemplos con curl / PowerShell

### 7.1 Obtener un token

**curl (Linux/macOS/Windows)**:
```bash
TOKEN=$(curl -s http://localhost:8081/api/v1/auth/admin-token | jq -r .access_token)
echo $TOKEN
```

**PowerShell (Windows)**:
```powershell
$response = Invoke-RestMethod -Uri "http://localhost:8081/api/v1/auth/admin-token"
$token = $response.access_token
Write-Host "Token: $token"
```

### 7.2 Listar reservas

**curl**:
```bash
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/reservas
```

**PowerShell**:
```powershell
$headers = @{ Authorization = "Bearer $token" }
Invoke-RestMethod -Uri "http://localhost:8080/api/v1/reservas" -Headers $headers | Format-List
```

### 7.3 Crear una reserva

**curl**:
```bash
curl -X POST http://localhost:8080/api/v1/reservas \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "nroReser": "RES00010",
    "fechaReser": "2026-07-01",
    "horaReser": "09:00:00",
    "codCli": "C0001",
    "idProg": 1,
    "codDest": "D001"
  }'
```

**PowerShell**:
```powershell
$body = @{
  nroReser   = "RES00010"
  fechaReser = "2026-07-01"
  horaReser  = "09:00:00"
  codCli     = "C0001"
  idProg     = 1
  codDest    = "D001"
} | ConvertTo-Json

Invoke-RestMethod -Uri "http://localhost:8080/api/v1/reservas" `
  -Method Post -Headers $headers -Body $body -ContentType "application/json"
```

### 7.4 Actualizar una reserva

```bash
curl -X PUT http://localhost:8080/api/v1/reservas/RES00010 \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "nroReser": "RES00010",
    "fechaReser": "2026-07-15",
    "horaReser": "11:00:00",
    "codCli": "C0002",
    "idProg": 2,
    "codDest": "D002"
  }'
```

### 7.5 Eliminar una reserva

```bash
curl -X DELETE http://localhost:8080/api/v1/reservas/RES00010 \
  -H "Authorization: Bearer $TOKEN" \
  -v
```

### 7.6 Probar RBAC (debe fallar con 403)

```bash
# 1. Obtener token de USER (sin permisos de ADMIN)
USER_TOKEN=$(curl -s http://localhost:8081/api/v1/auth/user-token | jq -r .access_token)

# 2. Intentar crear una reserva con token de USER
curl -X POST http://localhost:8080/api/v1/reservas \
  -H "Authorization: Bearer $USER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{ ... }'
# Respuesta esperada: 403 Forbidden
```

### 7.7 Probar Rate Limit (debe fallar con 429)

```bash
# Hacer 25 requests rápidas (límite es 20/s)
for i in {1..25}; do
  curl -s -o /dev/null -w "Req $i: %{http_code}\n" \
    -H "Authorization: Bearer $TOKEN" \
    http://localhost:8080/api/v1/reservas
done
# Las primeras 20: 200 OK
# Las siguientes 5: 429 Too Many Requests
```

### 7.8 Ver headers de respuesta

```bash
curl -i -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/reservas
# Verás:
# HTTP/1.1 200 OK
# X-Rate-Limit-Limit: 20
# X-Rate-Limit-Remaining: 19
# X-Service-Name: ms-reserva
# Content-Type: application/json
```

---

## 8. Colección Postman / Insomnia

### 8.1 Postman

Importar este JSON en Postman (Import → Raw text):

```json
{
  "info": {
    "name": "Examen DAD 2.1 - Transporte",
    "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"
  },
  "variable": [
    { "key": "baseUrl", "value": "http://localhost:8080" },
    { "key": "msReservaUrl", "value": "http://localhost:8081" },
    { "key": "token", "value": "" }
  ],
  "item": [
    {
      "name": "Auth",
      "item": [
        {
          "name": "Get User Token",
          "request": {
            "method": "GET",
            "url": "{{msReservaUrl}}/api/v1/auth/user-token"
          }
        },
        {
          "name": "Get Admin Token",
          "request": {
            "method": "GET",
            "url": "{{msReservaUrl}}/api/v1/auth/admin-token"
          }
        },
        {
          "name": "Custom Token",
          "request": {
            "method": "POST",
            "url": "{{msReservaUrl}}/api/v1/auth/token",
            "header": [{ "key": "Content-Type", "value": "application/json" }],
            "body": {
              "mode": "raw",
              "raw": "{\n  \"username\": \"test\",\n  \"roles\": [\"ROLE_USER\"]\n}"
            }
          }
        }
      ]
    },
    {
      "name": "Reservas",
      "item": [
        {
          "name": "Listar todas",
          "request": {
            "method": "GET",
            "url": "{{baseUrl}}/api/v1/reservas",
            "header": [{ "key": "Authorization", "value": "Bearer {{token}}" }]
          }
        },
        {
          "name": "Obtener por número",
          "request": {
            "method": "GET",
            "url": "{{baseUrl}}/api/v1/reservas/RES00001",
            "header": [{ "key": "Authorization", "value": "Bearer {{token}}" }]
          }
        },
        {
          "name": "Por fecha",
          "request": {
            "method": "GET",
            "url": "{{baseUrl}}/api/v1/reservas/por-fecha?fecha=2026-06-16",
            "header": [{ "key": "Authorization", "value": "Bearer {{token}}" }]
          }
        },
        {
          "name": "Por cliente",
          "request": {
            "method": "GET",
            "url": "{{baseUrl}}/api/v1/reservas/por-cliente/C0001",
            "header": [{ "key": "Authorization", "value": "Bearer {{token}}" }]
          }
        },
        {
          "name": "Crear (ADMIN)",
          "request": {
            "method": "POST",
            "url": "{{baseUrl}}/api/v1/reservas",
            "header": [
              { "key": "Authorization", "value": "Bearer {{token}}" },
              { "key": "Content-Type", "value": "application/json" }
            ],
            "body": {
              "mode": "raw",
              "raw": "{\n  \"nroReser\": \"RES00010\",\n  \"fechaReser\": \"2026-07-01\",\n  \"horaReser\": \"09:00:00\",\n  \"codCli\": \"C0001\",\n  \"idProg\": 1,\n  \"codDest\": \"D001\"\n}"
            }
          }
        },
        {
          "name": "Actualizar (ADMIN)",
          "request": {
            "method": "PUT",
            "url": "{{baseUrl}}/api/v1/reservas/RES00010",
            "header": [
              { "key": "Authorization", "value": "Bearer {{token}}" },
              { "key": "Content-Type", "value": "application/json" }
            ],
            "body": {
              "mode": "raw",
              "raw": "{\n  \"nroReser\": \"RES00010\",\n  \"fechaReser\": \"2026-07-15\",\n  \"horaReser\": \"11:00:00\",\n  \"codCli\": \"C0002\",\n  \"idProg\": 2,\n  \"codDest\": \"D002\"\n}"
            }
          }
        },
        {
          "name": "Eliminar (ADMIN)",
          "request": {
            "method": "DELETE",
            "url": "{{baseUrl}}/api/v1/reservas/RES00010",
            "header": [{ "key": "Authorization", "value": "Bearer {{token}}" }]
          }
        }
      ]
    }
  ]
}
```

### 8.2 cURL collection (bash)

```bash
#!/bin/bash
BASE="http://localhost:8080"
MS="http://localhost:8081"

# 1. Obtener token
TOKEN=$(curl -s $MS/api/v1/auth/admin-token | jq -r .access_token)
AUTH="Authorization: Bearer $TOKEN"

# 2. Listar
echo "=== Listar reservas ==="
curl -s -H "$AUTH" $BASE/api/v1/reservas | jq .

# 3. Por fecha
echo "=== Reservas del 2026-06-16 ==="
curl -s -H "$AUTH" "$BASE/api/v1/reservas/por-fecha?fecha=2026-06-16" | jq .

# 4. Crear
echo "=== Crear reserva RES00010 ==="
curl -s -X POST -H "$AUTH" -H "Content-Type: application/json" $BASE/api/v1/reservas -d '{
  "nroReser": "RES00010",
  "fechaReser": "2026-07-01",
  "horaReser": "09:00:00",
  "codCli": "C0001",
  "idProg": 1,
  "codDest": "D001"
}' | jq .

# 5. Eliminar
echo "=== Eliminar RES00010 ==="
curl -s -X DELETE -H "$AUTH" $BASE/api/v1/reservas/RES00010 -w "HTTP %{http_code}\n"
```

---

## Apéndice: consideraciones de versionado

Si en el futuro se libera `v2`:

- Path: `/api/v2/reservas/**`
- Nueva ruta en API Gateway: `Path=/api/v2/reservas/**` → `StripPrefix=2` → `lb://ms-reserva-v2`
- Header `Accept: application/vnd.transporte.v2+json` para negociación.
- Mantener `v1` por 6-12 meses con `Sunset` y `Deprecation` headers (RFC 8594).
