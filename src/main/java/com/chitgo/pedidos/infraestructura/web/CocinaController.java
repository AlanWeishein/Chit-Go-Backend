package com.chitgo.pedidos.infraestructura.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.chitgo.pedidos.aplicacion.ColaDeCocinaService;
import com.chitgo.pedidos.aplicacion.dto.VistaDeCocinaDto;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;

/** HU-11. Sesión de Cocina: sin sesión responde 401 y sin el permiso, 403. Sin lógica de negocio. */
@RestController
@RequestMapping("/api/v1/cocina/pedidos")
@Tag(name = "Cocina",
        description = "La cola de pedidos y la disponibilidad de los platos (el Admin también la cambia).")
public class CocinaController {

    private final ColaDeCocinaService colaDeCocina;

    public CocinaController(ColaDeCocinaService colaDeCocina) {
        this.colaDeCocina = colaDeCocina;
    }

    @GetMapping
    @Operation(summary = "Devuelve la cola de cocina",
            description = "Permiso pedido.cambiar_estado_cocina. Las tres columnas del KDS: sin empezar "
                    + "(prioritarios primero), en preparación y listos.")
    @PreAuthorize("hasAuthority('pedido.cambiar_estado_cocina')")
    public VistaDeCocinaDto cola(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return colaDeCocina.obtener(usuario);
    }

    @PostMapping("/{id}/en-preparacion")
    @Operation(summary = "Pasa un pedido aprobado a En preparación",
            description = "Permiso pedido.cambiar_estado_cocina. Si el pedido no está aprobado, da 409.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('pedido.cambiar_estado_cocina')")
    public void enPreparacion(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id) {
        colaDeCocina.iniciarPreparacion(usuario, id);
    }

    @PostMapping("/{id}/listo")
    @Operation(summary = "Marca listo un pedido en preparación",
            description = "Permiso pedido.cambiar_estado_cocina. Avisa al mozo, al cliente y a la pantalla. Si el "
                    + "pedido no está en preparación, da 409.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('pedido.cambiar_estado_cocina')")
    public void listo(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id) {
        colaDeCocina.marcarListo(usuario, id);
    }
}
