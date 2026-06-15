package com.transporte.reserva.domain.exception;

/**
 * Excepción para errores de comunicación con servicios externos (Feign).
 */
public class ExternalServiceException extends BusinessException {
    public ExternalServiceException(String service, Throwable cause) {
        super("Error al comunicarse con el servicio externo: " + service, cause);
    }
}
