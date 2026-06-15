package com.transporte.reserva.domain.ports.out;

/**
 * Puerto de salida para validar la existencia lógica de clientes externos.
 * Implementado por el cliente Feign ClienteFeignClient.
 */
public interface ClienteValidatorPort {
    boolean existeCliente(String codCli);
}
