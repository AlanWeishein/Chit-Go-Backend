package com.chitgo.compartido.infraestructura.web;

import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Endpoint de prueba para verificar que el back levanta. Se borra cuando haya endpoints reales. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Ping", description = "Prueba que el back responde y deja la cookie `XSRF-TOKEN`. Es el paso 1.")
public class PingController {

    @GetMapping("/ping")
    @Operation(summary = "Comprueba que el back responde")
    public Map<String, String> ping() {
        return Map.of("estado", "ok");
    }
}
