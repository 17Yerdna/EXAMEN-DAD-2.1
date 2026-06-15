package com.transporte.reserva.domain.ports.out;

/**
 * Puerto de salida para validar la existencia lógica de destinos externos.
 */
public interface DestinoValidatorPort {
    boolean existeDestino(String codDest);
}
