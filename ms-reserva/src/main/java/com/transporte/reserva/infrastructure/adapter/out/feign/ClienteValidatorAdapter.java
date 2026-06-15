package com.transporte.reserva.infrastructure.adapter.out.feign;

import com.transporte.reserva.domain.ports.out.ClienteValidatorPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Adaptador que implementa ClienteValidatorPort usando ClienteFeignClient.
 * En modo MOCK, el Feign Client puede no tener un servicio real,
 * por lo que el fallback retorna true (asumiendo que existe).
 */
@Component
public class ClienteValidatorAdapter implements ClienteValidatorPort {

    private static final Logger log = LoggerFactory.getLogger(ClienteValidatorAdapter.class);
    private final ClienteFeignClient clienteFeignClient;

    public ClienteValidatorAdapter(ClienteFeignClient clienteFeignClient) {
        this.clienteFeignClient = clienteFeignClient;
    }

    @Override
    public boolean existeCliente(String codCli) {
        try {
            Boolean result = clienteFeignClient.existeCliente(codCli).get("existe");
            log.debug("Cliente {} existe: {}", codCli, result);
            return result != null ? result : true; // MOCK: si no retorna nada, asumimos true
        } catch (Exception e) {
            log.warn("Error al consultar servicio de clientes (usando MOCK=true): {}", e.getMessage());
            return true; // MOCK: en desarrollo retornamos true
        }
    }
}
