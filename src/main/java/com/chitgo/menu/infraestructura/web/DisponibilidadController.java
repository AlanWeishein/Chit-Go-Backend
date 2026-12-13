package com.chitgo.menu.infraestructura.web;

import java.util.List;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.chitgo.menu.aplicacion.CambiarDisponibilidadService;
import com.chitgo.menu.aplicacion.dto.CambioDeDisponibilidadDto;
import com.chitgo.menu.aplicacion.dto.PlatoDisponibilidadDto;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;

/**
 * HU-09, el panel de disponibilidad de Cocina y P-14 (Admin, también para sacar un plato de la carta). Desde la
 * ST-38 (V11) el permiso es de Cocina y del Admin de respaldo. Sin sesión responde 401 y sin el permiso, 403: Caja ya
 * no lo tiene (CP-23-07). Sin lógica de negocio.
 */
@RestController
@RequestMapping("/api/v1/platos")
@Tag(name = "Cocina",
        description = "La cola de pedidos y la disponibilidad de los platos (el Admin también la cambia).")
public class DisponibilidadController {

    private final CambiarDisponibilidadService disponibilidad;

    public DisponibilidadController(CambiarDisponibilidadService disponibilidad) {
        this.disponibilidad = disponibilidad;
    }

    /** Cocina no tiene menu.gestionar y no puede usar GET /admin/platos (propuesto en el chat el 29/10 para Caja). */
    @GetMapping
    @Operation(summary = "Lista los platos del local con su disponibilidad",
            description = "Permiso plato.cambiar_disponibilidad: lo usan Cocina y el Admin (RF-20); Caja recibe 403. "
                    + "Con los apagados, en el orden de la carta.")
    @PreAuthorize("hasAuthority('plato.cambiar_disponibilidad')")
    public List<PlatoDisponibilidadDto> listar(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return disponibilidad.listar(usuario);
    }

    @PatchMapping("/{id}/disponibilidad")
    @Operation(summary = "Apaga o prende un plato",
            description = "Permiso plato.cambiar_disponibilidad: lo usan Cocina y el Admin (RF-20); Caja recibe 403. "
                    + "Al apagarlo devuelve los pedidos que lo tienen. Un plato de otro local da 404.")
    @PreAuthorize("hasAuthority('plato.cambiar_disponibilidad')")
    public CambioDeDisponibilidadDto cambiar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable("id") Long id, @Valid @RequestBody DisponibilidadRequest cuerpo) {
        return disponibilidad.cambiar(usuario, id, cuerpo.disponible());
    }
}
