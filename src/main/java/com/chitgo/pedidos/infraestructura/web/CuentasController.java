package com.chitgo.pedidos.infraestructura.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.chitgo.pedidos.aplicacion.CerrarCuentaService;
import com.chitgo.pedidos.aplicacion.CuentasPorCobrarService;
import com.chitgo.pedidos.aplicacion.ReimprimirTicketService;
import com.chitgo.pedidos.aplicacion.dto.CuentaPorCobrarDto;
import com.chitgo.pedidos.aplicacion.dto.TicketDto;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;

/** HU-10. Sesión de Caja: sin sesión responde 401 y sin el permiso, 403. Sin lógica de negocio. */
@RestController
@RequestMapping("/api/v1/caja/cuentas")
@Tag(name = "Caja",
        description = "Aprobar, rechazar, priorizar y cancelar pedidos, cerrar cuentas, y la alerta de mesas sin mozo (que también ve el Admin).")
public class CuentasController {

    private final CuentasPorCobrarService cuentasPorCobrar;
    private final CerrarCuentaService cerrarCuenta;
    private final ReimprimirTicketService reimprimirTicket;

    public CuentasController(CuentasPorCobrarService cuentasPorCobrar, CerrarCuentaService cerrarCuenta,
            ReimprimirTicketService reimprimirTicket) {
        this.cuentasPorCobrar = cuentasPorCobrar;
        this.cerrarCuenta = cerrarCuenta;
        this.reimprimirTicket = reimprimirTicket;
    }

    /** Sin estado son ABIERTA y SOLICITADA; CERRADA o cualquier otro valor da 400 (lo valida el Service). */
    @GetMapping
    @Operation(summary = "Lista las cuentas por cobrar",
            description = "Permiso cuenta.cerrar. Sin estado, las abiertas y las solicitadas; CERRADA o cualquier "
                    + "otro valor da 400.")
    @PreAuthorize("hasAuthority('cuenta.cerrar')")
    public List<CuentaPorCobrarDto> porCobrar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @RequestParam(name = "estado", defaultValue = "ABIERTA,SOLICITADA") String estado) {
        return cuentasPorCobrar.obtener(usuario, estado);
    }

    /**
     * Cierra la cuenta y devuelve el ticket. El body es opcional: sin body es {@code {confirmar: false}}. Si hay que
     * confirmar, 409 con {@code codigo: CONFIRMAR_CIERRE} (lo arma ErroresDeCierre).
     */
    @PostMapping("/{id}/cerrar")
    @Operation(summary = "Cierra una cuenta y devuelve el ticket",
            description = "Permiso cuenta.cerrar. Si nadie la pidió o hay pedidos sin servir, da 409 con codigo "
                    + "CONFIRMAR_CIERRE; confirmado, cancela los sin servir y cierra.")
    @PreAuthorize("hasAuthority('cuenta.cerrar')")
    public TicketDto cerrar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
            @RequestBody(required = false) CerrarCuentaRequest cuerpo) {
        if (cuerpo == null) {
            return cerrarCuenta.cerrar(usuario, id, false, null);
        }
        return cerrarCuenta.cerrar(usuario, id, cuerpo.confirma(), cuerpo.pedidosACancelar());
    }

    /** El mismo ticket del cierre. Una cuenta que no está cerrada da 404, igual que una de otro local. */
    @GetMapping("/{id}/ticket")
    @Operation(summary = "Reimprime el ticket de una cuenta cerrada",
            description = "Permiso cuenta.cerrar. Una cuenta que no está cerrada da 404, igual que una de otro "
                    + "local.")
    @PreAuthorize("hasAuthority('cuenta.cerrar')")
    public TicketDto ticket(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id) {
        return reimprimirTicket.reimprimir(usuario, id);
    }
}
