package com.chitgo.pedidos.infraestructura.web;

import java.util.List;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.chitgo.pedidos.aplicacion.ColaDeAprobacionService;
import com.chitgo.pedidos.aplicacion.ResolverPedidoService;
import com.chitgo.pedidos.aplicacion.dto.PedidoPorAprobarDto;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;

/** HU-07. Sesión de Caja: sin sesión responde 401 y sin el permiso, 403. Sin lógica de negocio. */
@RestController
@RequestMapping("/api/v1/caja/pedidos")
@Tag(name = "Caja",
        description = "Aprobar, rechazar, priorizar y cancelar pedidos, cerrar cuentas, y la alerta de mesas sin mozo (que también ve el Admin).")
public class CajaController {

    private final ColaDeAprobacionService colaDeAprobacion;
    private final ResolverPedidoService resolverPedido;

    public CajaController(ColaDeAprobacionService colaDeAprobacion, ResolverPedidoService resolverPedido) {
        this.colaDeAprobacion = colaDeAprobacion;
        this.resolverPedido = resolverPedido;
    }

    /** Sin estado es PENDIENTE_APROBACION; cualquier otro da 400 (lo valida el Service). */
    @GetMapping
    @Operation(summary = "Lista los pedidos pendientes de aprobación",
            description = "Permiso pedido.aprobar_rechazar. Sin estado es PENDIENTE_APROBACION; cualquier otro valor "
                    + "da 400.")
    @PreAuthorize("hasAuthority('pedido.aprobar_rechazar')")
    public List<PedidoPorAprobarDto> cola(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @RequestParam(name = "estado", defaultValue = "PENDIENTE_APROBACION") String estado) {
        return colaDeAprobacion.obtener(usuario, estado);
    }

    @PostMapping("/{id}/aprobar")
    @Operation(summary = "Aprueba un pedido pendiente",
            description = "Permiso pedido.aprobar_rechazar. Pasa a la cola de cocina. Si ya fue cancelado o "
                    + "resuelto, o si otra caja lo resolvió un instante antes, da 409.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('pedido.aprobar_rechazar')")
    public void aprobar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id) {
        resolverPedido.aprobar(usuario, id);
    }

    /** Sin motivo, o con uno que no está en MotivoRechazo, 400. Si el front manda version, se ignora. */
    @PostMapping("/{id}/rechazar")
    @Operation(summary = "Rechaza un pedido pendiente con su motivo",
            description = "Permiso pedido.aprobar_rechazar. Sin motivo, o con uno que no está en MotivoRechazo, 400. "
                    + "Si ya fue cancelado o resuelto, o si otra caja lo resolvió un instante antes, da 409.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('pedido.aprobar_rechazar')")
    public void rechazar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
            @Valid @RequestBody RechazarPedidoRequest cuerpo) {
        resolverPedido.rechazar(usuario, id, cuerpo.motivo());
    }
}
