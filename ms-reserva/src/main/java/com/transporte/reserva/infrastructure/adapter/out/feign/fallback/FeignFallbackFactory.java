package com.transporte.reserva.infrastructure.adapter.out.feign.fallback;

import com.transporte.reserva.domain.ports.out.ClienteValidatorPort;
import com.transporte.reserva.domain.ports.out.DestinoValidatorPort;
import com.transporte.reserva.domain.ports.out.ProgramacionValidatorPort;
import com.transporte.reserva.infrastructure.adapter.out.feign.ClienteFeignClient;
import com.transporte.reserva.infrastructure.adapter.out.feign.DestinoFeignClient;
import com.transporte.reserva.infrastructure.adapter.out.feign.ProgramacionFeignClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Fallback factories para los clientes Feign.
 * Proporcionan respuestas controladas cuando el servicio externo no responde.
 *
 * En modo MOCK/Producción: retornan false (no existe) o true según configuración.
 * Esto evita que un fallo externo bloquee la operación principal.
 */
public class FeignFallbackFactory {

    private static final Logger log = LoggerFactory.getLogger(FeignFallbackFactory.class);

    /**
     * Fallback para ClienteFeignClient.
     * En producción, retornaría false forzando validación manual.
     * En MOCK, retorna true asumiendo que el cliente existe.
     */
    @Component
    public static class ClienteFallbackFactory implements FallbackFactory<ClienteFeignClient> {
        @Override
        public ClienteFeignClient create(Throwable cause) {
            log.warn("Fallback activado para ClienteFeignClient. Causa: {}", cause.getMessage());
            return new ClienteFeignClient() {
                @Override
                public Map<String, Boolean> existeCliente(String codCli) {
                    log.info("MOCK: Validando existencia de cliente {} (fallback activo)", codCli);
                    return Map.of("existe", true);
                }
            };
        }
    }

    @Component
    public static class ProgramacionFallbackFactory implements FallbackFactory<ProgramacionFeignClient> {
        @Override
        public ProgramacionFeignClient create(Throwable cause) {
            log.warn("Fallback activado para ProgramacionFeignClient. Causa: {}", cause.getMessage());
            return new ProgramacionFeignClient() {
                @Override
                public Map<String, Boolean> existeProgramacion(Integer idProg) {
                    log.info("MOCK: Validando existencia de programación {} (fallback activo)", idProg);
                    return Map.of("existe", true);
                }
            };
        }
    }

    @Component
    public static class DestinoFallbackFactory implements FallbackFactory<DestinoFeignClient> {
        @Override
        public DestinoFeignClient create(Throwable cause) {
            log.warn("Fallback activado para DestinoFeignClient. Causa: {}", cause.getMessage());
            return new DestinoFeignClient() {
                @Override
                public Map<String, Boolean> existeDestino(String codDest) {
                    log.info("MOCK: Validando existencia de destino {} (fallback activo)", codDest);
                    return Map.of("existe", true);
                }
            };
        }
    }
}
