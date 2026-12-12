package com.chitgo.pedidos.infraestructura.web;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.chitgo.pedidos.aplicacion.ColaDeCocinaService;
import com.chitgo.pedidos.aplicacion.GestionDeColaService;
import com.chitgo.pedidos.aplicacion.dto.PedidosAprobadosDto;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;

@RestController
@RequestMapping("/api/v1/caja/pedidos")
@Tag(name = "Caja",
        description = "Aprobar, rechazar, priorizar y cancelar pedidos, cerrar cuentas, y la alerta de mesas sin mozo (que también ve el Admin).")
public class GestionDeColaController {
    public record PrioridadRequest(@NotNull Boolean prioridadManual) {}
    public record CancelarLoteRequest(@NotNull @Size(min = 1, max = 100) List<@NotNull @Positive Long> pedidoIds) {}

    private final GestionDeColaService servicio;
    private final ColaDeCocinaService colaDeCocina;

    public GestionDeColaController(GestionDeColaService servicio, ColaDeCocinaService colaDeCocina) {
        this.servicio = servicio;
        this.colaDeCocina = colaDeCocina;
    }

    /** ST-17, P-36: los aprobados que Caja puede priorizar o cancelar, en el orden de la cola de cocina. */
    @GetMapping("/aprobados")
    @Operation(summary = "Lista los pedidos aprobados que Caja puede priorizar o cancelar",
            description = "Permiso pedido.priorizar (P-36). En el orden de la cola de cocina, sin los listos.")
    @PreAuthorize("hasAuthority('pedido.priorizar')")
    public PedidosAprobadosDto aprobados(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return colaDeCocina.obtenerAprobados(usuario);
    }

    @PutMapping("/{id}/prioridad")
    @Operation(summary = "Prioriza un pedido de la cola de cocina o le saca la prioridad",
            description = "Permiso pedido.priorizar. Si el pedido no está aprobado o la cuenta está cerrada, da 409.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('pedido.priorizar')")
    public void priorizar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
            @Valid @RequestBody PrioridadRequest cuerpo) {
        servicio.priorizar(usuario, id, cuerpo.prioridadManual());
    }

    @PostMapping("/{id}/cancelar")
    @Operation(summary = "Cancela un pedido",
            description = "Permiso pedido.cancelar. Solo uno pendiente o aprobado: si no, o si la cuenta está "
                    + "cerrada, da 409.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('pedido.cancelar')")
    public void cancelar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id) {
        servicio.cancelar(usuario, List.of(id));
    }

    @PostMapping("/cancelar")
    @Operation(summary = "Cancela varios pedidos de una vez",
            description = "Permiso pedido.cancelar. Entre 1 y 100 ids distintos. Se cancelan todos o ninguno: si uno "
                    + "no se puede cancelar, da 409.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('pedido.cancelar')")
    public void cancelarLote(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody CancelarLoteRequest cuerpo) {
        servicio.cancelar(usuario, cuerpo.pedidoIds());
    }
}
