package com.transporte.reserva.infrastructure.adapter.in.controller;

import com.transporte.reserva.domain.exception.ReservaNotFoundException;
import com.transporte.reserva.domain.model.Reserva;
import com.transporte.reserva.domain.ports.in.ReservaUseCase;
import com.transporte.reserva.infrastructure.adapter.in.dto.ReservaMapper;
import com.transporte.reserva.infrastructure.adapter.in.dto.ReservaRequestDTO;
import com.transporte.reserva.infrastructure.adapter.in.dto.ReservaResponseDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * Adaptador de entrada - Controlador REST para gestión de reservas.
 * Ruta base: /api/v1/reservas
 *
 * RBAC:
 * - GET: ROLE_USER o ROLE_ADMIN
 * - POST/PUT/DELETE: ROLE_ADMIN
 */
@RestController
@RequestMapping("/api/v1/reservas")
@Tag(name = "Reservas", description = "API para gestión de reservas de transporte terrestre")
public class ReservaController {

    private static final Logger log = LoggerFactory.getLogger(ReservaController.class);
    private final ReservaUseCase reservaUseCase;

    public ReservaController(ReservaUseCase reservaUseCase) {
        this.reservaUseCase = reservaUseCase;
    }

    @Operation(summary = "Crear nueva reserva", description = "Crea una reserva. Requiere rol ADMIN.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Reserva creada"),
        @ApiResponse(responseCode = "400", description = "Datos inválidos"),
        @ApiResponse(responseCode = "403", description = "Acceso denegado")
    })
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ReservaResponseDTO> crearReserva(@Valid @RequestBody ReservaRequestDTO request) {
        log.info("POST /api/v1/reservas - Creando reserva: {}", request.nroReser());
        Reserva reserva = ReservaMapper.toDomain(request);
        Reserva created = reservaUseCase.crearReserva(reserva);
        return ResponseEntity.status(HttpStatus.CREATED).body(ReservaResponseDTO.fromDomain(created));
    }

    @Operation(summary = "Obtener reserva por número")
    @GetMapping("/{nroReser}")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<ReservaResponseDTO> obtenerReserva(
            @Parameter(description = "Número de reserva (8 caracteres)") @PathVariable String nroReser) {
        log.debug("GET /api/v1/reservas/{}", nroReser);
        Reserva reserva = reservaUseCase.obtenerReservaPorNro(nroReser)
            .orElseThrow(() -> new ReservaNotFoundException(nroReser));
        return ResponseEntity.ok(ReservaResponseDTO.fromDomain(reserva));
    }

    @Operation(summary = "Listar todas las reservas")
    @GetMapping
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<List<ReservaResponseDTO>> listarReservas() {
        log.debug("GET /api/v1/reservas - Listando todas");
        List<ReservaResponseDTO> reservas = reservaUseCase.listarTodasLasReservas()
            .stream()
            .map(ReservaResponseDTO::fromDomain)
            .toList();
        return ResponseEntity.ok(reservas);
    }

    @Operation(summary = "Listar reservas por fecha")
    @GetMapping("/por-fecha")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<List<ReservaResponseDTO>> listarPorFecha(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        log.debug("GET /api/v1/reservas/por-fecha?fecha={}", fecha);
        List<ReservaResponseDTO> reservas = reservaUseCase.listarReservasPorFecha(fecha)
            .stream()
            .map(ReservaResponseDTO::fromDomain)
            .toList();
        return ResponseEntity.ok(reservas);
    }

    @Operation(summary = "Listar reservas por cliente")
    @GetMapping("/por-cliente/{codCli}")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<List<ReservaResponseDTO>> listarPorCliente(@PathVariable String codCli) {
        log.debug("GET /api/v1/reservas/por-cliente/{}", codCli);
        List<ReservaResponseDTO> reservas = reservaUseCase.listarReservasPorCliente(codCli)
            .stream()
            .map(ReservaResponseDTO::fromDomain)
            .toList();
        return ResponseEntity.ok(reservas);
    }

    @Operation(summary = "Actualizar reserva", description = "Requiere rol ADMIN.")
    @PutMapping("/{nroReser}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ReservaResponseDTO> actualizarReserva(
            @PathVariable String nroReser,
            @Valid @RequestBody ReservaRequestDTO request) {
        log.info("PUT /api/v1/reservas/{} - Actualizando", nroReser);
        Reserva reserva = ReservaMapper.toDomain(request);
        Reserva updated = reservaUseCase.actualizarReserva(reserva);
        return ResponseEntity.ok(ReservaResponseDTO.fromDomain(updated));
    }

    @Operation(summary = "Eliminar reserva", description = "Requiere rol ADMIN.")
    @DeleteMapping("/{nroReser}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> eliminarReserva(@PathVariable String nroReser) {
        log.info("DELETE /api/v1/reservas/{}", nroReser);
        reservaUseCase.eliminarReserva(nroReser);
        return ResponseEntity.noContent().build();
    }
}
