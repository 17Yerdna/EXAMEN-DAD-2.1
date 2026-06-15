package com.transporte.reserva.domain.ports.out;

/**
 * Puerto de salida para validar la existencia lógica de programaciones externas.
 */
public interface ProgramacionValidatorPort {
    boolean existeProgramacion(Integer idProg);
}
