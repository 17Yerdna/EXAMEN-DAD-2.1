package com.transporte.reserva.domain.exception;

/**
 * Excepción base para violaciones de reglas de negocio.
 */
public class BusinessException extends RuntimeException {
    public BusinessException(String message) {
        super(message);
    }

    public BusinessException(String message, Throwable cause) {
        super(message, cause);
    }
}
