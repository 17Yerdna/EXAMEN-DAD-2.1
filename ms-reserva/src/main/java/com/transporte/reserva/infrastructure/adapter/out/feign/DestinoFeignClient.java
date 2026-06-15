package com.transporte.reserva.infrastructure.adapter.out.feign;

import com.transporte.reserva.infrastructure.adapter.out.feign.fallback.FeignFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.Map;

/**
 * Cliente Feign para ms-destino (Mock).
 */
@FeignClient(
    name = "ms-destino",
    url = "${app.feign.destino-service:http://ms-destino:8084}",
    fallbackFactory = FeignFallbackFactory.DestinoFallbackFactory.class
)
public interface DestinoFeignClient {

    @GetMapping("/api/v1/destinos/{codDest}/existe")
    Map<String, Boolean> existeDestino(@PathVariable("codDest") String codDest);
}
