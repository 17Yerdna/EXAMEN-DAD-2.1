# INSTALL.md — Guía de instalación detallada

> Esta guía está escrita para que el evaluador pueda levantar el sistema desde cero, incluso si nunca ha usado Docker ni Spring Boot.

---

## Índice

1. [Requisitos previos](#1-requisitos-previos)
2. [Verificación de requisitos](#2-verificación-de-requisitos)
3. [Obtener el código](#3-obtener-el-código)
4. [Construir los microservicios](#4-construir-los-microservicios)
5. [Levantar la infraestructura](#5-levantar-la-infraestructura)
6. [Verificar que todo funciona](#6-verificar-que-todo-funciona)
7. [Acceder a las herramientas](#7-acceder-a-las-herramientas)
8. [Detener y limpiar](#8-detener-y-limpiar)
9. [Solución de problemas](#9-solución-de-problemas)

---

## 1. Requisitos previos

| Herramienta | Versión mínima | Verificación | Enlace |
|---|---|---|---|
| **Java JDK** | 17 | `java -version` | https://adoptium.net/ |
| **Maven** | 3.8 | `mvn -version` | https://maven.apache.org/download.cgi |
| **Docker Desktop** | 4.x (con Compose v2) | `docker --version` y `docker compose version` | https://www.docker.com/products/docker-desktop/ |
| **RAM libre** | 8 GB | — | — |
| **Disco libre** | 6 GB | — | — |
| **Puertos libres** | 5432, 8080, 8081, 8761, 8888 | — | — |
| **Git** | 2.x | `git --version` | https://git-scm.com/ |
| **curl** | cualquiera | `curl --version` | preinstalado en macOS/Linux; Windows 10/11 trae `curl.exe` |

### Sistema operativo soportado

- **Windows 10/11** con WSL2 o Hyper-V (Docker Desktop lo configura).
- **macOS** 11+ (Intel o Apple Silicon).
- **Linux** (Ubuntu 20.04+, Debian 11+, Fedora 35+).

---

## 2. Verificación de requisitos

Abre una terminal (PowerShell en Windows, Terminal/Shell en macOS/Linux) y ejecuta:

```bash
java -version
# Esperado: openjdk version "17.x.x" o superior

mvn -version
# Esperado: Apache Maven 3.8.x o superior
# Debe mostrar Java home apuntando a JDK 17+

docker --version
# Esperado: Docker version 24.x o superior

docker compose version
# Esperado: Docker Compose version v2.x o superior
```

**En Windows** (PowerShell):

```powershell
java -version
mvn -version
docker --version
docker compose version
```

Si Docker muestra error tipo `Cannot connect to the Docker daemon`, abre **Docker Desktop** y espera a que el icono quede en verde.

---

## 3. Obtener el código

### Opción A — Clonar desde GitHub

```bash
git clone https://github.com/17Yerdna/EXAMEN-DAD-2.1.git
cd EXAMEN-DAD-2.1
```

### Opción B — Descargar ZIP

1. Ir a https://github.com/17Yerdna/EXAMEN-DAD-2.1
2. Click en **Code → Download ZIP**.
3. Descomprimir y entrar a la carpeta.

---

## 4. Construir los microservicios

> Si vas a usar `start.ps1` (Windows) o `docker compose up -d` directamente, **el primer arranque también compila**, pero es más rápido compilar una vez y luego levantar.

### 4.1 Compilación automática (Windows)

```powershell
.\start.ps1
```

El script:
1. Verifica Docker, Java, Maven.
2. Compila los 4 microservicios.
3. Levanta Docker Compose.
4. Espera a que los 4 servicios estén `UP` (timeout 2-3 min).
5. Muestra las URLs.

### 4.2 Compilación manual (multiplataforma)

Compila en este orden estricto (las dependencias entre Eureka/Config y los otros MS no son de build, pero compilar en orden ayuda a ver errores temprano):

```bash
# Desde la raíz del proyecto
cd ms-lib-config-server && mvn clean package -DskipTests && cd ..
cd ms-lib-registry-server && mvn clean package -DskipTests && cd ..
cd ms-lib-api-gateway && mvn clean package -DskipTests && cd ..
cd ms-reserva && mvn clean package -DskipTests && cd ..
```

Cada comando produce un JAR en `target/`, por ejemplo:
- `ms-lib-config-server/target/ms-lib-config-server-1.0.0.jar`
- `ms-reserva/target/ms-reserva-1.0.0.jar`

> **Nota**: el flag `-DskipTests` evita correr los tests (que no hay aún) y acelera la compilación. Si quieres ejecutarlos, quítalo.

### 4.3 Errores comunes al compilar

| Error | Causa | Solución |
|---|---|---|
| `JAVA_HOME not found` | Variable de entorno sin apuntar al JDK | `setx JAVA_HOME "C:\Program Files\Eclipse Adoptium\jdk-17.x.x"` (Windows) o `export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64` (Linux) |
| `invalid target release: 17` | Maven usa un JDK < 17 | `mvn -v` debe mostrar `Java version: 17.x`. Actualizar `JAVA_HOME`. |
| `Could not resolve dependencies` | Sin conexión a internet Maven Central | Verificar proxy/firewall o reintentar. |
| `OutOfMemoryError` durante build | Heap de Maven pequeño | `set MAVEN_OPTS=-Xmx2g` (Windows) o `export MAVEN_OPTS="-Xmx2g"` (Linux). |

---

## 5. Levantar la infraestructura

Una vez compilados los 4 JAR, levanta los contenedores:

```bash
docker compose up -d
```

El flag `-d` corre en segundo plano. Docker Compose:

1. Crea la red `transporte-net` (bridge).
2. Crea el volumen `transporte_postgres_data` (persistencia de Postgres).
3. Levanta **postgres** → espera a que el healthcheck pase.
4. Levanta **ms-lib-config-server**, **ms-lib-registry-server**, **ms-lib-api-gateway** y **ms-reserva** en paralelo.
5. Cada MS espera 60-90s en su healthcheck (descarga y arranca JVM).

**Tiempo total esperado**: 2-3 minutos desde cero en una máquina moderna.

### 5.1 Ver el progreso

```bash
docker compose ps
# Verás "Up" / "Up (healthy)" / "starting"

docker compose logs -f
# Logs en vivo de todos los servicios (Ctrl+C para salir)

docker compose logs -f ms-reserva
# Solo logs de ms-reserva
```

### 5.2 Orden de arranque (importante)

Docker respeta `depends_on`, pero los `condition: service_healthy` añaden espera activa:

1. `postgres` → hasta `pg_isready` retorne 0.
2. `ms-lib-config-server` → hasta que `/actuator/health` retorne 200.
3. `ms-lib-registry-server` y resto → esperan a Config Server (no bloquean).
4. `ms-reserva` → espera a Postgres + Config + Eureka.

---

## 6. Verificar que todo funciona

### 6.1 Health checks

```bash
curl http://localhost:8888/actuator/health
# {"status":"UP"}

curl http://localhost:8761/actuator/health
# {"status":"UP"}

curl http://localhost:8080/actuator/health
# {"status":"UP"}

curl http://localhost:8081/actuator/health
# {"status":"UP"}
```

### 6.2 Eureka: ver microservicios registrados

Abrir en el navegador: **http://localhost:8761**

- Usuario: `eurekaadmin`
- Contraseña: `eurekasecret2024`

En la sección **Instances currently registered with Eureka** deberían aparecer:

| Application | AMIs | Availability Zones | Status |
|---|---|---|---|
| MS-LIB-CONFIG-SERVER | n/a (1) | (1) | UP (1) |
| MS-LIB-REGISTRY-SERVER | n/a (1) | (1) | UP (1) |
| MS-LIB-API-GATEWAY | n/a (1) | (1) | UP (1) |
| MS-RESERVA | n/a (1) | (1) | UP (1) |

> Nota: **MS-LIB-REGISTRY-SERVER** y **MS-LIB-CONFIG-SERVER** pueden no aparecer en Eureka porque Eureka está configurado con `register-with-eureka: false` y Config Server igual. Esto es intencional.

### 6.3 Probar el API con un token

```bash
# 1. Obtener token
TOKEN=$(curl -s http://localhost:8081/api/v1/auth/user-token | jq -r .access_token)

# 2. Listar reservas
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/reservas
```

Si no tienes `jq`, sustituye por:

```bash
TOKEN=$(curl -s http://localhost:8081/api/v1/auth/user-token | grep -oP '"access_token":"\K[^"]+')
```

En **Windows PowerShell**:

```powershell
$resp = Invoke-RestMethod http://localhost:8081/api/v1/auth/user-token
$token = $resp.access_token
Invoke-RestMethod -Headers @{Authorization="Bearer $token"} http://localhost:8080/api/v1/reservas
```

---

## 7. Acceder a las herramientas

| Herramienta | URL | Credenciales | Notas |
|---|---|---|---|
| **Eureka Dashboard** | http://localhost:8761 | `eurekaadmin` / `eurekasecret2024` | Ver instancias registradas |
| **Config Server** | http://localhost:8888/ms-reserva/default | `configadmin` / `configsecret2024` | Ver config servida |
| **API Gateway (Swagger redirect)** | http://localhost:8080/swagger-ui.html | (usa JWT) | Redirige a ms-reserva |
| **MS Reserva Swagger** | http://localhost:8081/swagger-ui.html | público | OpenAPI 3 |
| **MS Reserva OpenAPI JSON** | http://localhost:8081/v3/api-docs | público | Para Postman/Insomnia |
| **PostgreSQL (DBeaver/pgAdmin)** | `localhost:5432` | `reserva_user` / `reserva_pass` | DB `db_reserva` |
| **Actuator (cualquier MS)** | `http://localhost:<puerto>/actuator` | público (algunos endpoints) | health, info, metrics, prometheus |

---

## 8. Detener y limpiar

### 8.1 Detener (conserva datos)

```bash
docker compose down
```

### 8.2 Detener y borrar volúmenes (reset total)

```bash
docker compose down -v
```

Esto borra la base de datos. Al volver a `up -d`, `schema.sql` se ejecuta de nuevo con las 4 reservas de prueba.

### 8.3 Limpiar imágenes huérfanas

```bash
docker system prune -a --volumes
```

⚠️ Esto borra **todas** las imágenes y volúmenes de Docker, no solo las de este proyecto. Usar con cuidado.

---

## 9. Solución de problemas

### 9.1 `port is already allocated`

```text
ERROR: for postgres  Cannot start service postgres: driver failed programming external connectivity on endpoint transporte-postgres: Error starting userland proxy: listen tcp4 0.0.0.0:5432: bind: address already in use
```

**Causa**: otro proceso usa el puerto 5432 (típicamente una instalación local de PostgreSQL).
**Solución A** (recomendada): detener la otra instancia.
**Solución B** (workaround): cambiar el mapeo en `docker-compose.yml` de `"5432:5432"` a `"55432:5432"` y actualizar `DB_PORT` en los servicios que lo usan.

### 9.2 ms-reserva arranca pero no se conecta a Postgres

```text
org.postgresql.util.PSQLException: Connection to postgres:5432 refused
```

**Causa**: ms-reserva arrancó antes que postgres estuviera healthy.
**Solución**: `docker compose restart ms-reserva` (debería esperar al healthcheck automáticamente). Si no, `docker compose down && docker compose up -d`.

### 9.3 Eureka muestra 0 instancias

1. Esperar 30-60s; el `lease-renewal-interval` es 10s.
2. Verificar `docker compose logs ms-reserva` y buscar `DiscoveryClient` o errores de registro.
3. Comprobar que las credenciales en la URL de Eureka coincidan: `eurekaadmin:eurekasecret2024`.

### 9.4 401 Unauthorized en cualquier endpoint

```json
{"timestamp":"...","status":401,"error":"Unauthorized","message":"Token JWT inválido o expirado"}
```

**Causa**: token ausente, mal formado o expirado.
**Solución**: obtener uno nuevo con `GET /api/v1/auth/user-token` y enviarlo en el header `Authorization: Bearer <token>`.

### 9.5 403 Forbidden al hacer POST/PUT/DELETE

```json
{"timestamp":"...","status":403,"error":"Forbidden","message":"No tiene permisos suficientes..."}
```

**Causa**: el token tiene `ROLE_USER` y el endpoint requiere `ROLE_ADMIN`.
**Solución**: usar `GET /api/v1/auth/admin-token`.

### 9.6 429 Too Many Requests

```text
HTTP/1.1 429 Too Many Requests
X-Rate-Limit-Limit: 20
X-Rate-Limit-Remaining: 0
X-Rate-Limit-Reset: 1
Retry-After: 1
```

**Causa**: el API Gateway limita a 20 req/s por IP.
**Solución**: reducir la velocidad del cliente o esperar 1 segundo.

### 9.7 `Unable to start ConfigServer` / `Cannot clone or checkout repository`

**Causa**: el perfil `native` no necesita Git. Verificar `spring.profiles.active: native` en `application.yml` del Config Server.
**Solución**: no usar `git` profile; este proyecto usa `native` que lee de `classpath:/config/`.

### 9.8 Los tests de Maven fallan (si los agregas)

```bash
mvn test
```

Si fallan por timeout de Testcontainers, asegurarse de tener Docker corriendo. Los tests actuales son solo de build (no hay tests unitarios aún).

### 9.9 Permisos en Linux

```text
permission denied while trying to connect to the Docker daemon socket
```

**Solución**: `sudo usermod -aG docker $USER` y cerrar sesión.

### 9.10 `no main manifest attribute` al ejecutar un JAR

```bash
java -jar ms-reserva/target/ms-reserva-1.0.0.jar
# no main manifest attribute
```

**Causa**: el JAR no se compiló con `spring-boot-maven-plugin` (repackage). Este proyecto **sí** lo incluye, así que debería funcionar. Si pasa, ejecuta `mvn clean package` de nuevo en ese módulo.

---

## Anexo: instalación de requisitos por sistema

### Windows

1. **Java 17**: descargar e instalar [Adoptium Temurin 17](https://adoptium.net/). Marcar "Set JAVA_HOME" y "Add to PATH" en el instalador.
2. **Maven**: descargar [Apache Maven 3.9.x (binaries zip)](https://maven.apache.org/download.cgi), descomprimir en `C:\Tools\apache-maven-3.9.x` y agregar `C:\Tools\apache-maven-3.9.x\bin` al PATH.
3. **Docker Desktop**: descargar [Docker Desktop for Windows](https://www.docker.com/products/docker-desktop/). Requiere WSL2 o Hyper-V. Reiniciar tras instalar.
4. **Verificar** (PowerShell):
   ```powershell
   java -version
   mvn -version
   docker --version
   docker compose version
   ```

### macOS

```bash
brew install openjdk@17 maven
brew install --cask docker
brew install jq
```

Abrir Docker Desktop, esperar a que diga "Docker is running".

### Ubuntu / Debian

```bash
sudo apt update
sudo apt install -y openjdk-17-jdk maven curl jq
# Docker
sudo apt install -y ca-certificates curl gnupg
sudo install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg | sudo gpg --dearmor -o /etc/apt/keyrings/docker.gpg
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.gpg] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "$VERSION_CODENAME") stable" | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
sudo apt update
sudo apt install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo usermod -aG docker $USER
# Cerrar sesión y volver a entrar
```
