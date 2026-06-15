package com.transporte.reserva.infrastructure.adapter.in.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.transporte.reserva.domain.model.Reserva;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * DTO para respuestas con datos de reserva.
 */
public record ReservaResponseDTO(
    String nroReser,
    @JsonFormat(pattern = "yyyy-MM-dd") LocalDate fechaReser,
    @JsonFormat(pattern = "HH:mm:ss") LocalTime horaReser,
    String codCli,
    Integer idProg,
    String codDest
) {
    public static ReservaResponseDTO fromDomain(Reserva reserva) {
        return new ReservaResponseDTO(
            reserva.getNroReser(),
            reserva.getFechaReser(),
            reserva.getHoraReser(),
            reserva.getCodCli(),
            reserva.getIdProg(),
            reserva.getCodDest()
        );
    }
}
