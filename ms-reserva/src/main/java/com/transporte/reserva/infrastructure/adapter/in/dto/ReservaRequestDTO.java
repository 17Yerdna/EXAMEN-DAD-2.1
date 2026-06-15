package com.transporte.reserva.infrastructure.adapter.in.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * DTO para peticiones de creación/actualización de reserva.
 * Implementa las validaciones JSR-380 según el prompt.
 */
public record ReservaRequestDTO(

    @NotBlank(message = "El número de reserva es obligatorio")
    @Size(min = 8, max = 8, message = "El número de reserva debe tener exactamente 8 caracteres")
    String nroReser,

    @NotNull(message = "La fecha de reserva es obligatoria")
    @FutureOrPresent(message = "La fecha de reserva no puede ser en el pasado")
    @JsonFormat(pattern = "yyyy-MM-dd")
    LocalDate fechaReser,

    @NotNull(message = "La hora de reserva es obligatoria")
    @JsonFormat(pattern = "HH:mm:ss")
    LocalTime horaReser,

    @NotBlank(message = "El código de cliente es obligatorio")
    @Size(min = 5, max = 5, message = "El código de cliente debe tener exactamente 5 caracteres")
    String codCli,

    @NotNull(message = "El ID de programación es obligatorio")
    Integer idProg,

    @NotBlank(message = "El código de destino es obligatorio")
    @Size(min = 4, max = 4, message = "El código de destino debe tener exactamente 4 caracteres")
    String codDest
) {}
