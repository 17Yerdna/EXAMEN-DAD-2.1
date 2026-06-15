package com.transporte.reserva.infrastructure.adapter.out.feign;

import com.transporte.reserva.domain.ports.out.DestinoValidatorPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class DestinoValidatorAdapter implements DestinoValidatorPort {

    private static final Logger log = LoggerFactory.getLogger(DestinoValidatorAdapter.class);
    private final DestinoFeignClient destinoFeignClient;

    public DestinoValidatorAdapter(DestinoFeignClient destinoFeignClient) {
        this.destinoFeignClient = destinoFeignClient;
    }

    @Override
    public boolean existeDestino(String codDest) {
        try {
            Boolean result = destinoFeignClient.existeDestino(codDest).get("existe");
            log.debug("Destino {} existe: {}", codDest, result);
            return result != null ? result : true;
        } catch (Exception e) {
            log.warn("Error al consultar servicio de destinos (MOCK=true): {}", e.getMessage());
            return true;
        }
    }
}
