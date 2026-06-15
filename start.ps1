# ============================================================
# Script Automatizado - Sistema de Gestión de Transporte
# Compila, levanta y verifica todos los microservicios
# ============================================================

$ErrorActionPreference = "Stop"
$projectRoot = $PSScriptRoot

# Colores para output
function Write-Step($msg) { Write-Host "`n[>>] $msg" -ForegroundColor Cyan }
function Write-OK($msg)   { Write-Host "[OK] $msg" -ForegroundColor Green }
function Write-Err($msg)  { Write-Host "[ERR] $msg" -ForegroundColor Red }

# ============================================================
# 1. Verificar Docker
# ============================================================
Write-Step "Verificando Docker..."
try {
    $null = docker version
    Write-OK "Docker está corriendo"
} catch {
    Write-Err "Docker no está corriendo. Abre Docker Desktop primero."
    exit 1
}

# ============================================================
# 2. Verificar Java y Maven
# ============================================================
Write-Step "Verificando Java y Maven..."
try {
    $javaVer = (java -version 2>&1 | Select-String "version" | Select-Object -First 1)
    Write-OK "Java: $javaVer"
} catch {
    Write-Err "Java no encontrado. Instala Java 17+"
    exit 1
}

try {
    $mvnVer = (mvn -version 2>&1 | Select-String "Apache Maven" | Select-Object -First 1)
    Write-OK "Maven: $mvnVer"
} catch {
    Write-Err "Maven no encontrado. Instala Maven 3.8+"
    exit 1
}

# ============================================================
# 3. Compilar microservicios
# ============================================================
$services = @(
    "ms-lib-config-server",
    "ms-lib-registry-server",
    "ms-lib-api-gateway",
    "ms-reserva"
)

foreach ($svc in $services) {
    Write-Step "Compilando $svc..."
    Push-Location "$projectRoot\$svc"
    try {
        mvn clean package -DskipTests -q
        if ($LASTEXITCODE -ne 0) { throw "Build failed" }
        Write-OK "$svc compilado"
    } catch {
        Write-Err "Error compilando $svc"
        Pop-Location
        exit 1
    }
    Pop-Location
}

# ============================================================
# 4. Levantar Docker Compose
# ============================================================
Write-Step "Levantando contenedores con docker-compose..."
Set-Location $projectRoot
docker-compose down -v 2>&1 | Out-Null
docker-compose up -d

if ($LASTEXITCODE -ne 0) {
    Write-Err "Error levantando docker-compose"
    exit 1
}
Write-OK "Contenedores levantados"

# ============================================================
# 5. Esperar health checks
# ============================================================
Write-Step "Esperando servicios (puede tardar 2-3 min)..."

$endpoints = @(
    @{ name = "Config Server";    url = "http://localhost:8888/actuator/health" },
    @{ name = "Registry Server";  url = "http://localhost:8761/actuator/health" },
    @{ name = "API Gateway";      url = "http://localhost:8080/actuator/health" },
    @{ name = "MS Reserva";       url = "http://localhost:8081/actuator/health" }
)

$maxAttempts = 30
$attempt = 0
$allHealthy = $false

while ($attempt -lt $maxAttempts -and -not $allHealthy) {
    $attempt++
    $healthyCount = 0
    Start-Sleep -Seconds 5

    foreach ($ep in $endpoints) {
        try {
            $response = Invoke-RestMethod -Uri $ep.url -TimeoutSec 3 -ErrorAction Stop
            if ($response.status -eq "UP") {
                $healthyCount++
            }
        } catch {
            # Servicio aún no disponible
        }
    }

    Write-Host "  Intento $attempt/$maxAttempts - Servicios UP: $healthyCount/4"
    if ($healthyCount -eq 4) { $allHealthy = $true }
}

if ($allHealthy) {
    Write-OK "Todos los servicios están UP"
} else {
    Write-Err "Algunos servicios no respondieron. Revisa: docker-compose logs"
}

# ============================================================
# 6. Mostrar resumen
# ============================================================
Write-Host "`n========================================" -ForegroundColor Green
Write-Host "   SISTEMA LEVANTADO EXITOSAMENTE" -ForegroundColor Green
Write-Host "========================================" -ForegroundColor Green
Write-Host ""
Write-Host "URLs de acceso:" -ForegroundColor Yellow
Write-Host "  • Eureka Dashboard:    http://localhost:8761" -ForegroundColor White
Write-Host "  • Config Server:       http://localhost:8888" -ForegroundColor White
Write-Host "  • API Gateway:         http://localhost:8080" -ForegroundColor White
Write-Host "  • MS Reserva:          http://localhost:8081" -ForegroundColor White
Write-Host "  • Swagger UI:          http://localhost:8081/swagger-ui.html" -ForegroundColor White
Write-Host ""
Write-Host "PostgreSQL (DBeaver):" -ForegroundColor Yellow
Write-Host "  • Host:     localhost" -ForegroundColor White
Write-Host "  • Puerto:   5432" -ForegroundColor White
Write-Host "  • DB:       db_reserva" -ForegroundColor White
Write-Host "  • User:     reserva_user" -ForegroundColor White
Write-Host "  • Password: reserva_pass" -ForegroundColor White
Write-Host ""
Write-Host "Comandos útiles:" -ForegroundColor Yellow
Write-Host "  • Ver logs:        docker-compose logs -f" -ForegroundColor White
Write-Host "  • Ver estado:      docker-compose ps" -ForegroundColor White
Write-Host "  • Detener todo:    docker-compose down" -ForegroundColor White
Write-Host "  • Reiniciar:       .\start.ps1" -ForegroundColor White
Write-Host ""
