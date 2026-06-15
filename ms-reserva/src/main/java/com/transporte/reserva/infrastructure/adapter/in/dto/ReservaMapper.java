package com.transporte.reserva.infrastructure.adapter.in.dto;

import com.transporte.reserva.domain.model.Reserva;

/**
 * Mapper entre DTOs y modelo de dominio.
 */
public class ReservaMapper {

    private ReservaMapper() {
        // Utility class
    }

    public static Reserva toDomain(ReservaRequestDTO dto) {
        return Reserva.builder()
            .nroReser(dto.nroReser())
            .fechaReser(dto.fechaReser())
            .horaReser(dto.horaReser())
            .codCli(dto.codCli())
            .idProg(dto.idProg())
            .codDest(dto.codDest())
            .build();
    }
}
