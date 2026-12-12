package com.chitgo.pedidos.infraestructura.web;

import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.chitgo.pedidos.aplicacion.MozoService;
import com.chitgo.pedidos.aplicacion.dto.AvisoDto;
import com.chitgo.pedidos.aplicacion.dto.MesaDeMozoDto;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;

@RestController
@RequestMapping("/api/v1/mozo")
@Tag(name = "Mozo", description = "Las mesas asignadas, los avisos, el pedido servido y las notificaciones push.")
public class MozoController {
    private final MozoService servicio;

    public MozoController(MozoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/mesas")
    @Operation(summary = "Lista las mesas del mozo",
            description = "Permiso mesa.ver_asignadas. Sus mesas asignadas; con todas=true, el salón completo.")
    @PreAuthorize("hasAuthority('mesa.ver_asignadas')")
    public List<MesaDeMozoDto> mesas(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @RequestParam(name = "todas", defaultValue = "false") boolean todas) {
        return servicio.mesas(usuario, todas);
    }

    @GetMapping("/avisos")
    @Operation(summary = "Lista los avisos de las mesas del mozo",
            description = "Permiso aviso.atender. Por defecto, solo los pendientes de cuentas sin cerrar.")
    @PreAuthorize("hasAuthority('aviso.atender')")
    public List<AvisoDto> avisos(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @RequestParam(name = "pendientes", defaultValue = "true") boolean pendientes) {
        return servicio.avisos(usuario, pendientes);
    }

    @PostMapping("/avisos/{id}/atender")
    @Operation(summary = "Marca atendido un aviso",
            description = "Permiso aviso.atender. La mesa tiene que estar asignada al mozo (si no, 403). Si ya fue "
                    + "atendido o la cuenta está cerrada, da 409.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('aviso.atender')")
    public void atender(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id) {
        servicio.atender(usuario, id);
    }

    @PostMapping("/pedidos/{id}/servido")
    @Operation(summary = "Marca servido un pedido listo",
            description = "Permiso pedido.marcar_servido. La mesa tiene que estar asignada al mozo (si no, 403). Si "
                    + "el pedido no está listo, da 409.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('pedido.marcar_servido')")
    public void servir(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id) {
        servicio.servir(usuario, id);
    }
}
