package com.transporte.reserva.infrastructure.adapter.out.feign;

import com.transporte.reserva.infrastructure.adapter.out.feign.fallback.FeignFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.Map;

/**
 * Cliente Feign para ms-programacion (Mock).
 */
@FeignClient(
    name = "ms-programacion",
    url = "${app.feign.programacion-service:http://ms-programacion:8083}",
    fallbackFactory = FeignFallbackFactory.ProgramacionFallbackFactory.class
)
public interface ProgramacionFeignClient {

    @GetMapping("/api/v1/programaciones/{idProg}/existe")
    Map<String, Boolean> existeProgramacion(@PathVariable("idProg") Integer idProg);
}
