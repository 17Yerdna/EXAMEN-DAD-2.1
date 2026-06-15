# DEVELOPER.md — Guía para desarrolladores

> Esta guía está dirigida a quien va a **extender o mantener** el proyecto. Explica cómo está organizado el código, qué convenciones seguir, cómo agregar un nuevo microservicio o un nuevo endpoint.

---

## Índice

1. [Convenciones del proyecto](#1-convenciones-del-proyecto)
2. [Estructura interna de ms-reserva (Hexagonal)](#2-estructura-interna-de-ms-reserva-hexagonal)
3. [Cómo agregar un nuevo endpoint](#3-cómo-agregar-un-nuevo-endpoint)
4. [Cómo agregar un nuevo microservicio](#4-cómo-agregar-un-nuevo-microservicio)
5. [Cómo agregar un campo a Reserva](#5-cómo-agregar-un-campo-a-reserva)
6. [Cómo agregar un nuevo puerto externo (Feign)](#6-cómo-agregar-un-nuevo-puerto-externo-feign)
7. [Testing](#7-testing)
8. [Estilo de código y linters](#8-estilo-de-código-y-linters)
9. [Git workflow](#9-git-workflow)
10. [Debugging y troubleshooting del código](#10-debugging-y-troubleshooting-del-código)

---

## 1. Convenciones del proyecto

### 1.1 Lenguaje y estilo

- **Java 17**: records, sealed classes, pattern matching, `var` (con moderación).
- **Lombok**: NO se usa. Preferimos `record` para inmutabilidad y constructores explícitos.
- **Indentación**: 4 espacios, sin tabs.
- **Línea máxima**: 120 caracteres (recomendado).
- **Comentarios**: en español, concisos, en `/** */` para JavaDoc y `//` para aclaraciones.

### 1.2 Naming

| Elemento | Convención | Ejemplo |
|---|---|---|
| Clases | PascalCase | `ReservaServiceImpl` |
| Interfaces | PascalCase (sin prefijo `I`) | `ReservaUseCase`, `ReservaRepositoryPort` |
| Métodos | camelCase, verbos | `crearReserva`, `obtenerReservaPorNro` |
| Variables | camelCase | `nroReser`, `fechaReser` |
| Constantes | UPPER_SNAKE_CASE | `CAPACITY`, `PERIOD` |
| Paquetes | lowercase, singular | `com.transporte.reserva.domain.model` |
| DTOs request/response | sufijo `Request`/`Response` | `ReservaRequestDTO`, `ReservaResponseDTO` |
| Puertos de entrada | sufijo `UseCase` | `ReservaUseCase` |
| Puertos de salida | sufijo `Port` | `ReservaRepositoryPort` |
| Adaptadores de salida | sufijo `Adapter` | `ReservaRepositoryAdapter` |
| Excepciones de dominio | sufijo `Exception` | `ReservaNotFoundException` |
| Tests | sufijo `Test` o `IT` (integration) | `ReservaServiceTest`, `ReservaControllerIT` |

### 1.3 Anotaciones preferidas

- `@Override` siempre en overrides.
- `@Nullable` / `@NonNull` de `jakarta.annotation` cuando aplique.
- `@Value` (inmutable) en lugar de `@Autowired` en campos.
- Inyección por **constructor** (no por campo).
- `@RestController` + `@RequestMapping` (no `@Controller` puro).
- `@Transactional` a nivel de clase en servicios (readOnly en métodos de lectura).

### 1.4 Manejo de errores

- **Dominio**: `BusinessException`, `ReservaNotFoundException`, `ExternalServiceException`.
- **Nunca** capturar `Exception` en servicios de aplicación.
- **Nunca** loguear y relanzar (logs duplicados).
- **Validación** en 3 capas: DTO, dominio, BD.

---

## 2. Estructura interna de ms-reserva (Hexagonal)

```
ms-reserva/
├── src/main/java/com/transporte/reserva/
│   │
│   ├── ReservaApplication.java                     # @SpringBootApplication
│   │
│   ├── domain/                                     # 🟢 CAPA PURA
│   │   ├── model/                                  # Entidades de dominio
│   │   │   └── Reserva.java
│   │   ├── exception/                              # Excepciones de negocio
│   │   │   ├── BusinessException.java
│   │   │   ├── ReservaNotFoundException.java
│   │   │   └── ExternalServiceException.java
│   │   └── ports/                                  # Interfaces (contratos)
│   │       ├── in/
│   │       │   └── ReservaUseCase.java
│   │       └── out/
│   │           ├── ReservaRepositoryPort.java
│   │           ├── ClienteValidatorPort.java
│   │           ├── ProgramacionValidatorPort.java
│   │           └── DestinoValidatorPort.java
│   │
│   ├── application/                                # 🟡 CASOS DE USO
│   │   └── service/
│   │       └── ReservaServiceImpl.java
│   │
│   └── infrastructure/                             # 🔵 ADAPTADORES
│       ├── adapter/in/                             # Entrada (REST)
│       │   ├── controller/
│       │   │   ├── ReservaController.java
│       │   │   └── AuthController.java
│       │   └── dto/
│       │       ├── ReservaRequestDTO.java
│       │       ├── ReservaResponseDTO.java
│       │       └── ReservaMapper.java
│       ├── adapter/out/                            # Salida (BD, Feign)
│       │   ├── persistence/
│       │   │   ├── entity/ReservaEntity.java
│       │   │   ├── repository/ReservaJpaRepository.java
│       │   │   └── adapter/ReservaRepositoryAdapter.java
│       │   └── feign/
│       │       ├── ClienteFeignClient.java
│       │       ├── ClienteValidatorAdapter.java
│       │       ├── ProgramacionFeignClient.java
│       │       ├── ProgramacionValidatorAdapter.java
│       │       ├── DestinoFeignClient.java
│       │       ├── DestinoValidatorAdapter.java
│       │       └── fallback/FeignFallbackFactory.java
│       ├── config/                                 # Configuración técnica
│       │   ├── SecurityConfig.java
│       │   ├── JwtAuthConverter.java
│       │   └── OpenApiConfig.java
│       └── handler/
│           └── GlobalExceptionHandler.java
│
├── src/main/resources/
│   ├── application.yml                             # Config local (fallback)
│   ├── application-dev.yml
│   ├── schema.sql                                  # DDL + datos de prueba
│   └── logback-spring.xml                          # (opcional) config de logs
│
└── pom.xml
```

### 2.1 Reglas de dependencia (estrictas)

| Capa | Puede importar de | NO puede importar de |
|---|---|---|
| `domain` | `java.*`, `javax.*`, `jakarta.*` (sin Spring) | `org.springframework.*`, JPA, Feign |
| `application` | `domain`, `org.springframework.stereotype`, `org.springframework.transaction` | `infrastructure.*`, JPA |
| `infrastructure` | `domain`, `application`, `org.springframework.*`, JPA, Feign | — |
| `ReservaApplication` | Todas | — |

> **Test rápido** (en CI):
> ```bash
> # domain no debe tener imports de Spring
> grep -r "import org.springframework" ms-reserva/src/main/java/com/transporte/reserva/domain/
> # → 0 líneas
> ```

---

## 3. Cómo agregar un nuevo endpoint

Ejemplo: agregar `GET /api/v1/reservas/activas` que devuelva solo reservas con `fechaReser >= hoy`.

### 3.1 Puerto de entrada (domain)

```java
// domain/ports/in/ReservaUseCase.java
public interface ReservaUseCase {
    // ... métodos existentes ...

    List<Reserva> listarReservasActivas();  // ← NUEVO
}
```

### 3.2 Implementación (application)

```java
// application/service/ReservaServiceImpl.java
@Override
@Transactional(readOnly = true)
public List<Reserva> listarReservasActivas() {
    log.debug("Listando reservas activas");
    return reservaRepositoryPort.listarActivas(LocalDate.now());
}
```

### 3.3 Puerto de salida (domain)

```java
// domain/ports/out/ReservaRepositoryPort.java
public interface ReservaRepositoryPort {
    // ... métodos existentes ...

    List<Reserva> listarActivas(LocalDate fecha);  // ← NUEVO
}
```

### 3.4 Adaptador de salida (infrastructure)

```java
// infrastructure/adapter/out/persistence/adapter/ReservaRepositoryAdapter.java
@Override
public List<Reserva> listarActivas(LocalDate fecha) {
    return jpa.findByFechaReserGreaterThanEqualOrderByFechaReserAsc(fecha)
        .stream()
        .map(this::toDomain)
        .toList();
}
```

```java
// infrastructure/adapter/out/persistence/repository/ReservaJpaRepository.java
public interface ReservaJpaRepository extends JpaRepository<ReservaEntity, String> {
    // ... existentes ...

    List<ReservaEntity> findByFechaReserGreaterThanEqualOrderByFechaReserAsc(LocalDate fecha);
}
```

### 3.5 Controller (infrastructure)

```java
// infrastructure/adapter/in/controller/ReservaController.java
@GetMapping("/activas")
@PreAuthorize("hasAnyRole('USER', 'ADMIN')")
public ResponseEntity<List<ReservaResponseDTO>> listarActivas() {
    List<ReservaResponseDTO> reservas = reservaUseCase.listarReservasActivas()
        .stream()
        .map(ReservaResponseDTO::fromDomain)
        .toList();
    return ResponseEntity.ok(reservas);
}
```

### 3.6 Documentar

Actualizar `API.md` y agregar `@Operation` en el controller.

### 3.7 Probar

```bash
mvn -pl ms-reserva test
docker compose up -d --build ms-reserva
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/reservas/activas
```

---

## 4. Cómo agregar un nuevo microservicio

Ejemplo: agregar `ms-pago` para gestionar pagos de reservas.

### 4.1 Estructura

```
ExamenDAD2.1/
└── ms-pago/
    ├── pom.xml
    ├── Dockerfile (opcional, si quieres imagen custom)
    └── src/
        ├── main/
        │   ├── java/com/transporte/pago/
        │   │   └── PagoApplication.java
        │   └── resources/
        │       └── application.yml
        └── test/
```

### 4.2 `pom.xml` (mínimo)

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project ...>
    <modelVersion>4.0.0</modelVersion>
    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>3.2.5</version>
        <relativePath/>
    </parent>

    <groupId>com.transporte</groupId>
    <artifactId>ms-pago</artifactId>
    <version>1.0.0</version>
    <packaging>jar</packaging>

    <properties>
        <java.version>17</java.version>
        <maven.compiler.source>17</maven.compiler.source>
        <maven.compiler.target>17</maven.compiler.target>
    </properties>

    <dependencies>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-web</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-actuator</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.cloud</groupId>
            <artifactId>spring-cloud-starter-config</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.cloud</groupId>
            <artifactId>spring-cloud-starter-netflix-eureka-client</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-test</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>

    <dependencyManagement>
        <dependencies>
            <dependency>
                <groupId>org.springframework.cloud</groupId>
                <artifactId>spring-cloud-dependencies</artifactId>
                <version>2023.0.1</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>
        </dependencies>
    </dependencyManagement>

    <build>
        <finalName>ms-pago-1.0.0</finalName>
        <plugins>
            <plugin>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-maven-plugin</artifactId>
            </plugin>
        </plugins>
    </build>
</project>
```

### 4.3 `application.yml`

```yaml
server:
  port: 8085

spring:
  application:
    name: ms-pago
  config:
    import: "configserver:http://configadmin:configsecret2024@ms-lib-config-server:8888/?fail-fast=false"

eureka:
  client:
    service-url:
      defaultZone: http://eurekaadmin:eurekasecret2024@${EUREKA_HOST:localhost}:8761/eureka/

management:
  endpoints:
    web:
      exposure:
        include: health,info,metrics,prometheus
```

### 4.4 Registrar en `docker-compose.yml`

```yaml
  ms-pago:
    image: eclipse-temurin:17-jre-alpine
    container_name: ms-pago
    restart: always
    depends_on:
      - ms-lib-registry-server
      - ms-lib-config-server
    working_dir: /app
    volumes:
      - ./ms-pago/target/ms-pago-1.0.0.jar:/app/app.jar:ro
    environment:
      EUREKA_HOST: ms-lib-registry-server
      EUREKA_USER: eurekaadmin
      EUREKA_PASSWORD: eurekasecret2024
    ports:
      - "8085:8085"
    command: ["java", "-jar", "app.jar"]
    networks:
      - transporte-net
```

### 4.5 Agregar ruta en `ms-lib-api-gateway`

```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: ms-pago
          uri: lb://ms-pago
          predicates:
            - Path=/api/v1/pagos/**
          filters:
            - StripPrefix=2
```

### 4.6 Compilar y arrancar

```bash
cd ms-pago && mvn clean package -DskipTests && cd ..
docker compose up -d --build ms-pago
```

---

## 5. Cómo agregar un campo a Reserva

Ejemplo: agregar `observaciones VARCHAR(500)` a la tabla `reserva`.

### 5.1 Base de datos (`schema.sql`)

```sql
DROP TABLE IF EXISTS reserva CASCADE;

CREATE TABLE reserva (
    nro_reser     CHAR(8)  PRIMARY KEY,
    fecha_reser   DATE     NOT NULL,
    hora_reser    TIME     NOT NULL,
    cod_cli       CHAR(5)  NOT NULL,
    id_prog       INTEGER  NOT NULL,
    cod_dest      CHAR(4)  NOT NULL,
    observaciones VARCHAR(500),  -- ← NUEVO

    CONSTRAINT chk_nro_reser_length CHECK (LENGTH(nro_reser) = 8),
    ...
);
```

### 5.2 Dominio (`Reserva.java`)

```java
public final class Reserva {
    private final String nroReser;
    private final LocalDate fechaReser;
    private final LocalTime horaReser;
    private final String codCli;
    private final Integer idProg;
    private final String codDest;
    private final String observaciones;  // ← NUEVO

    private Reserva(Builder builder) {
        // ... existing ...
        this.observaciones = builder.observaciones;
        validate();
    }

    private void validate() {
        // ... existing validations ...
        if (observaciones != null && observaciones.length() > 500) {
            throw new IllegalArgumentException("Las observaciones no pueden exceder 500 caracteres");
        }
    }

    public static class Builder {
        // ... existing ...
        private String observaciones;

        public Builder observaciones(String observaciones) {
            this.observaciones = observaciones;
            return this;
        }
        // ... existing ...
    }

    public String getObservaciones() { return observaciones; }
}
```

### 5.3 DTO (`ReservaRequestDTO.java`)

```java
public record ReservaRequestDTO(
    // ... existing ...
    @Size(max = 500, message = "Las observaciones no pueden exceder 500 caracteres")
    String observaciones
) {}
```

### 5.4 DTO (`ReservaResponseDTO.java`)

```java
public record ReservaResponseDTO(
    // ... existing ...
    String observaciones
) {
    public static ReservaResponseDTO fromDomain(Reserva r) {
        return new ReservaResponseDTO(
            r.getNroReser(), r.getFechaReser(), r.getHoraReser(),
            r.getCodCli(), r.getIdProg(), r.getCodDest(),
            r.getObservaciones()  // ← NUEVO
        );
    }
}
```

### 5.5 Mapper (`ReservaMapper.java`)

```java
public static Reserva toDomain(ReservaRequestDTO dto) {
    return Reserva.builder()
        // ... existing ...
        .observaciones(dto.observaciones())  // ← NUEVO
        .build();
}
```

### 5.6 Entidad JPA (`ReservaEntity.java`)

```java
@Entity
@Table(name = "reserva")
public class ReservaEntity {
    // ... existing ...
    @Column(name = "observaciones", length = 500)
    private String observaciones;  // ← NUEVO

    public String getObservaciones() { return observaciones; }
    public void setObservaciones(String observaciones) { this.observaciones = observaciones; }
}
```

### 5.7 Adaptador (`ReservaRepositoryAdapter.java`)

```java
private Reserva toDomain(ReservaEntity e) {
    return Reserva.builder()
        // ... existing ...
        .observaciones(e.getObservaciones())  // ← NUEVO
        .build();
}

private ReservaEntity toEntity(Reserva r) {
    ReservaEntity e = new ReservaEntity();
    // ... existing ...
    e.setObservaciones(r.getObservaciones());  // ← NUEVO
    return e;
}
```

### 5.8 Recompilar y desplegar

```bash
mvn -pl ms-reserva clean package -DskipTests
docker compose up -d --build ms-reserva
```

---

## 6. Cómo agregar un nuevo puerto externo (Feign)

Ejemplo: agregar validación contra `ms-pago` (verificar que el cliente tenga saldo).

### 6.1 Puerto de salida (domain)

```java
// domain/ports/out/PagoValidatorPort.java
public interface PagoValidatorPort {
    boolean clienteTieneSaldo(String codCli, BigDecimal monto);
}
```

### 6.2 Feign Client (infrastructure)

```java
// infrastructure/adapter/out/feign/PagoFeignClient.java
@FeignClient(
    name = "ms-pago",
    fallbackFactory = FeignFallbackFactory.class
)
public interface PagoFeignClient {
    @GetMapping("/api/v1/pagos/clientes/{codCli}/saldo")
    SaldoResponse obtenerSaldo(@PathVariable String codCli);

    record SaldoResponse(BigDecimal saldo) {}
}
```

### 6.3 Adaptador

```java
// infrastructure/adapter/out/feign/PagoValidatorAdapter.java
@Component
public class PagoValidatorAdapter implements PagoValidatorPort {
    private final PagoFeignClient feign;

    public PagoValidatorAdapter(PagoFeignClient feign) {
        this.feign = feign;
    }

    @Override
    public boolean clienteTieneSaldo(String codCli, BigDecimal monto) {
        try {
            return feign.obtenerSaldo(codCli).saldo().compareTo(monto) >= 0;
        } catch (Exception e) {
            return false;  // o lanzar ExternalServiceException
        }
    }
}
```

### 6.4 Configuración de Resilience4j

Agregar en `ms-reserva.yml` (Config Server):

```yaml
resilience4j:
  circuitbreaker:
    instances:
      pagoService:
        sliding-window-size: 10
        minimum-number-of-calls: 5
        failure-rate-threshold: 50
        wait-duration-in-open-state: 10s
  retry:
    instances:
      pagoService:
        max-attempts: 2
        wait-duration: 1s
  timelimiter:
    instances:
      pagoService:
        timeout-duration: 2s
```

### 6.5 Usar en el servicio de aplicación

```java
// application/service/ReservaServiceImpl.java
@Override
public Reserva crearReserva(Reserva reserva) {
    if (reservaRepositoryPort.existe(reserva.getNroReser())) {
        throw new BusinessException("Ya existe...");
    }
    validarReferenciasExternas(reserva);
    if (!pagoValidatorPort.clienteTieneSaldo(reserva.getCodCli(), BigDecimal.ZERO)) {
        throw new BusinessException("El cliente no tiene saldo suficiente");
    }
    return reservaRepositoryPort.guardar(reserva);
}
```

---

## 7. Testing

### 7.1 Stack de testing

- **JUnit 5** (`spring-boot-starter-test`).
- **Mockito** para mocks.
- **AssertJ** para aserciones fluidas.
- **Testcontainers** (opcional) para tests de integración con Postgres real.
- **WireMock** (opcional) para mockear Feign clients.

### 7.2 Estructura recomendada

```
ms-reserva/src/test/java/com/transporte/reserva/
├── domain/
│   └── model/ReservaTest.java                      # Test unitario puro
├── application/
│   └── service/ReservaServiceImplTest.java         # Test unitario con mocks
└── infrastructure/
    ├── adapter/in/controller/ReservaControllerIT.java  # Integration (MockMvc)
    └── adapter/out/persistence/ReservaRepositoryAdapterIT.java  # @DataJpaTest
```

### 7.3 Test unitario del dominio (sin Spring)

```java
// domain/model/ReservaTest.java
class ReservaTest {

    @Test
    void debeCrearReservaValida() {
        Reserva r = Reserva.builder()
            .nroReser("RES00001")
            .fechaReser(LocalDate.now().plusDays(1))
            .horaReser(LocalTime.of(10, 0))
            .codCli("C0001")
            .idProg(1)
            .codDest("D001")
            .build();

        assertThat(r.getNroReser()).isEqualTo("RES00001");
    }

    @Test
    void debeFallarSiNroReserNoEs8Caracteres() {
        assertThatThrownBy(() -> Reserva.builder()
                .nroReser("CORT")
                .fechaReser(LocalDate.now().plusDays(1))
                .horaReser(LocalTime.of(10, 0))
                .codCli("C0001")
                .idProg(1)
                .codDest("D001")
                .build())
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("8 caracteres");
    }
}
```

### 7.4 Test unitario de aplicación (con Mockito)

```java
// application/service/ReservaServiceImplTest.java
@ExtendWith(MockitoExtension.class)
class ReservaServiceImplTest {

    @Mock ReservaRepositoryPort repository;
    @Mock ClienteValidatorPort clienteValidator;
    @Mock ProgramacionValidatorPort progValidator;
    @Mock DestinoValidatorPort destinoValidator;

    @InjectMocks ReservaServiceImpl service;

    @Test
    void debeCrearReservaSiNoExiste() {
        Reserva r = mockReserva();
        when(repository.existe(r.getNroReser())).thenReturn(false);
        when(clienteValidator.existeCliente(any())).thenReturn(true);
        when(progValidator.existeProgramacion(any())).thenReturn(true);
        when(destinoValidator.existeDestino(any())).thenReturn(true);
        when(repository.guardar(r)).thenReturn(r);

        Reserva created = service.crearReserva(r);

        assertThat(created).isEqualTo(r);
        verify(repository).guardar(r);
    }

    @Test
    void debeFallarSiYaExiste() {
        Reserva r = mockReserva();
        when(repository.existe(r.getNroReser())).thenReturn(true);

        assertThatThrownBy(() -> service.crearReserva(r))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("Ya existe");
    }
}
```

### 7.5 Test de integración del controller

```java
// infrastructure/adapter/in/controller/ReservaControllerIT.java
@WebMvcTest(ReservaController.class)
@Import({SecurityConfig.class, JwtAuthConverter.class, GlobalExceptionHandler.class})
class ReservaControllerIT {

    @Autowired MockMvc mockMvc;
    @MockBean ReservaUseCase useCase;

    @Test
    void debeListarReservasConTokenUser() throws Exception {
        when(useCase.listarTodasLasReservas()).thenReturn(List.of(mockReserva()));

        String token = generateToken("user", List.of("ROLE_USER"));

        mockMvc.perform(get("/api/v1/reservas")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].nroReser").value("RES00001"));
    }

    @Test
    void debeRetornar403SiNoEsAdmin() throws Exception {
        String token = generateToken("user", List.of("ROLE_USER"));

        mockMvc.perform(post("/api/v1/reservas")
                .header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isForbidden());
    }
}
```

### 7.6 Cobertura

```bash
mvn -pl ms-reserva test jacoco:report
# Reporte en: ms-reserva/target/site/jacoco/index.html
```

Meta sugerida: **80%+ en domain y application**, 60%+ en infrastructure.

---

## 8. Estilo de código y linters

### 8.1 Checkstyle / Spotless

Agregar al `pom.xml` raíz:

```xml
<plugin>
    <groupId>com.diffplug.spotless</groupId>
    <artifactId>spotless-maven-plugin</artifactId>
    <version>2.43.0</version>
    <configuration>
        <java>
            <googleJavaFormat/>
            <removeUnusedImports/>
            <trimTrailingWhitespace/>
            <endWithNewline/>
        </java>
    </configuration>
</plugin>
```

```bash
mvn spotless:apply   # formatear
mvn spotless:check   # solo verificar
```

### 8.2 SonarQube (opcional)

Para análisis estático de código, deuda técnica, code smells, vulnerabilidades.

```xml
<plugin>
    <groupId>org.sonarsource.scanner.maven</groupId>
    <artifactId>sonar-maven-plugin</artifactId>
    <version>3.9.1.2184</version>
</plugin>
```

```bash
mvn sonar:sonar -Dsonar.host.url=http://localhost:9000
```

### 8.3 Convenciones específicas

- **Evitar `Optional.get()`** sin `isPresent()`. Usar `orElseThrow`.
- **Evitar `return null`**. Preferir `Optional<T>` o lanzar excepción.
- **No usar `System.out.println`**. Usar SLF4J.
- **No capturar `Throwable`**. Solo `Exception` o subclases específicas.
- **Preferir composición sobre herencia**.
- **No usar `final` en parámetros locales** (ruido visual). Solo en campos de clase.

---

## 9. Git workflow

### 9.1 Convención de commits (Conventional Commits)

```
feat: agregar endpoint GET /api/v1/reservas/activas
fix: corregir validación de fecha en Reserva
docs: actualizar API.md con ejemplos curl
refactor: extraer ReservaMapper a clase dedicada
test: agregar tests para ReservaServiceImpl
chore: actualizar dependencias a Spring Boot 3.3
```

### 9.2 Convención de branches

| Prefijo | Uso |
|---|---|
| `main` | Producción (protegida) |
| `develop` | Integración |
| `feat/<nombre>` | Nueva funcionalidad |
| `fix/<nombre>` | Corrección |
| `docs/<nombre>` | Solo documentación |
| `release/<version>` | Preparación de release |

### 9.3 Flujo

```bash
# 1. Crear branch desde develop
git checkout develop
git pull
git checkout -b feat/reservas-activas

# 2. Desarrollar + commits
git add .
git commit -m "feat: listar reservas activas"

# 3. Push + PR
git push -u origin feat/reservas-activas
# Abrir PR en GitHub hacia develop

# 4. Review + merge → develop
# 5. Release: develop → main con tag
git tag v1.1.0
git push --tags
```

### 9.4 Hooks útiles (`.git/hooks/pre-commit`)

```bash
#!/bin/sh
# Bloquear commit directo a main
branch=$(git symbolic-ref --short HEAD)
if [ "$branch" = "main" ]; then
  echo "❌ No se puede commitear directo a main"
  exit 1
fi
```

---

## 10. Debugging y troubleshooting del código

### 10.1 Habilitar logs DEBUG

```yaml
logging:
  level:
    com.transporte.reserva: DEBUG
    org.springframework.security: DEBUG
    feign: DEBUG
    org.hibernate.SQL: DEBUG
    org.hibernate.orm.jdbc.bind: TRACE  # muestra parámetros
```

### 10.2 Problemas comunes

| Problema | Causa probable | Solución |
|---|---|---|
| `BeanCreationException: ReservaRepositoryAdapter` | Falta implementar `ReservaRepositoryPort` | Verificar `@Component` o `@Service` |
| `LazyInitializationException` | Acceder a relación lazy fuera de `@Transactional` | Usar `@Transactional(readOnly = true)` o DTO |
| `DataIntegrityViolationException` | Viola CHECK constraint o FK | Revisar logs de SQL |
| `404 Not Found` en todos los endpoints | Eureka no resolvió `lb://ms-reserva` | Esperar 30-60s y verificar Eureka dashboard |
| `401` constante con token válido | Clave JWT_SECRET distinta entre emisor y validador | Verificar variable de entorno |
| `FeignException: 404` | MS externo no expone la ruta esperada | Revisar `application.yml` de `ms-cliente` |
| `CircuitBreaker 'x' is OPEN` | Servicio externo caído > 50% en 10 calls | Revisar `docker compose logs <ms>` |
| `OutOfMemoryError` | HikariCP con demasiadas conexiones | Reducir `maximum-pool-size` |

### 10.3 Remote debugging (JVM)

```bash
# En docker-compose.yml, agregar al command:
command: ["java", "-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005", "-jar", "app.jar"]
ports:
  - "5005:5005"
```

Conectar desde IntelliJ: Run → Edit Configurations → Remote JVM Debug → Host `localhost`, Port `5005`.

### 10.4 Herramientas de diagnóstico

```bash
# Ver beans cargados
curl -H "Authorization: Bearer $TOKEN" http://localhost:8081/actuator/beans

# Ver mappings
curl http://localhost:8081/actuator/mappings

# Ver thread dump
curl http://localhost:8081/actuator/threaddump

# Ver metrics específicas
curl http://localhost:8081/actuator/metrics/http.server.requests
```

---

## Apéndice: checklist de PR

Antes de pedir review, verifica:

- [ ] El código compila (`mvn clean package -DskipTests`).
- [ ] Los tests pasan (`mvn test`).
- [ ] El código está formateado (`mvn spotless:apply`).
- [ ] No hay `System.out.println`, `TODO`, ni código comentado.
- [ ] No se commitean secretos, IPs, ni credenciales.
- [ ] Se actualizó la documentación (`API.md`, `ARCHITECTURE.md`).
- [ ] El commit sigue Conventional Commits.
- [ ] El branch está actualizado con `develop`.
