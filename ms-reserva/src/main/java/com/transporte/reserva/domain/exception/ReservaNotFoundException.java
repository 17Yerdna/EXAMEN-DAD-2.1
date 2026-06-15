package com.transporte.reserva.domain.exception;

/**
 * Excepción cuando no se encuentra una reserva por su número identificador.
 */
public class ReservaNotFoundException extends RuntimeException {
    public ReservaNotFoundException(String nroReser) {
        super("Reserva no encontrada con número: " + nroReser);
    }

    public ReservaNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}
