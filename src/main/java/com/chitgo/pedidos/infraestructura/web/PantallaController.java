package com.chitgo.pedidos.infraestructura.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.chitgo.pedidos.aplicacion.PantallaService;
import com.chitgo.pedidos.aplicacion.PantallaService.*;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;

@RestController
@Tag(name = "Pantalla de pedidos",
        description = "La pantalla del local con los pedidos en curso: es pública con su token, y el Admin consulta cómo acceder.")
public class PantallaController {
    private final PantallaService pantalla;
    public PantallaController(PantallaService pantalla) { this.pantalla = pantalla; }

    @GetMapping("/api/v1/pantalla/{tokenPantalla}/pedidos-en-curso")
    @Operation(summary = "Lista los pedidos en curso del local",
            description = "Público, con el token de la pantalla. Solo el pedido, la mesa y el estado: sin precios ni "
                    + "nombres (RF-31). Un token que no existe da 404.")
    public PantallaDto consultar(@PathVariable String tokenPantalla) { return pantalla.consultar(tokenPantalla); }

    @GetMapping("/api/v1/admin/pantalla")
    @Operation(summary = "Devuelve el token de la pantalla del local",
            description = "Permiso local.configurar. Con ese token se abre la pantalla pública de pedidos.")
    @PreAuthorize("hasAuthority('local.configurar')")
    public AccesoPantalla acceso(@AuthenticationPrincipal UsuarioAutenticado usuario) { return pantalla.acceso(usuario); }
}
