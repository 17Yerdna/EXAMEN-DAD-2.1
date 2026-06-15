package com.transporte.reserva.infrastructure.adapter.out.feign;

import com.transporte.reserva.domain.ports.out.ProgramacionValidatorPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ProgramacionValidatorAdapter implements ProgramacionValidatorPort {

    private static final Logger log = LoggerFactory.getLogger(ProgramacionValidatorAdapter.class);
    private final ProgramacionFeignClient programacionFeignClient;

    public ProgramacionValidatorAdapter(ProgramacionFeignClient programacionFeignClient) {
        this.programacionFeignClient = programacionFeignClient;
    }

    @Override
    public boolean existeProgramacion(Integer idProg) {
        try {
            Boolean result = programacionFeignClient.existeProgramacion(idProg).get("existe");
            log.debug("Programación {} existe: {}", idProg, result);
            return result != null ? result : true;
        } catch (Exception e) {
            log.warn("Error al consultar servicio de programaciones (MOCK=true): {}", e.getMessage());
            return true;
        }
    }
}
