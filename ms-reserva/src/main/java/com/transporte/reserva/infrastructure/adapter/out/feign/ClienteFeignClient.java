package com.transporte.reserva.infrastructure.adapter.out.feign;

import com.transporte.reserva.infrastructure.adapter.out.feign.fallback.FeignFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.Map;

/**
 * Cliente Feign para ms-cliente (Mock).
 * Configurado con Resilience4j Circuit Breaker + Retry + Fallback.
 */
@FeignClient(
    name = "ms-cliente",
    url = "${app.feign.cliente-service:http://ms-cliente:8082}",
    fallbackFactory = FeignFallbackFactory.ClienteFallbackFactory.class
)
public interface ClienteFeignClient {

    @GetMapping("/api/v1/clientes/{codCli}/existe")
    Map<String, Boolean> existeCliente(@PathVariable("codCli") String codCli);
}
