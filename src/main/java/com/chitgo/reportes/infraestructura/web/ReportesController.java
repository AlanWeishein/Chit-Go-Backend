package com.chitgo.reportes.infraestructura.web;

import java.time.LocalDate;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.chitgo.compartido.aplicacion.PaginaDto;
import com.chitgo.reportes.aplicacion.ConsultarReportesService;
import com.chitgo.reportes.aplicacion.ConsultarReportesService.*;
import com.chitgo.reportes.dominio.puertos.ReportesRepository.PlatoPedido;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;

@RestController
@RequestMapping("/api/v1/admin/reportes")
@PreAuthorize("hasAuthority('reporte.ver')")
@Tag(name = "Admin: reportes y auditoría",
        description = "Ventas, tiempos de preparación, platos más pedidos y el registro de auditoría.")
public class ReportesController {
    private final ConsultarReportesService reportes;
    public ReportesController(ConsultarReportesService reportes) { this.reportes = reportes; }

    @GetMapping("/ventas")
    @Operation(summary = "Devuelve las ventas del local entre dos fechas",
            description = "Solo lectura, permiso reporte.ver. Fechas inclusivas, en la zona del local. Un localId que "
                    + "no es el suyo da 404.")
    public VentasDto ventas(@AuthenticationPrincipal UsuarioAutenticado usuario, @RequestParam(required=false) Long localId,
            @RequestParam LocalDate desde, @RequestParam LocalDate hasta,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        return reportes.ventas(usuario, localId, desde, hasta, page, size);
    }

    @GetMapping("/tiempos-preparacion")
    @Operation(summary = "Devuelve los tiempos de preparación del local entre dos fechas",
            description = "Solo lectura, permiso reporte.ver. Fechas inclusivas, en la zona del local. Un localId que "
                    + "no es el suyo da 404.")
    public TiemposDto tiempos(@AuthenticationPrincipal UsuarioAutenticado usuario, @RequestParam(required=false) Long localId,
            @RequestParam LocalDate desde, @RequestParam LocalDate hasta,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        return reportes.tiempos(usuario, localId, desde, hasta, page, size);
    }

    @GetMapping("/platos-mas-pedidos")
    @Operation(summary = "Devuelve los platos más pedidos del local entre dos fechas",
            description = "Solo lectura, permiso reporte.ver. Fechas inclusivas, en la zona del local. Un localId que "
                    + "no es el suyo da 404.")
    public PaginaDto<PlatoPedido> platos(@AuthenticationPrincipal UsuarioAutenticado usuario, @RequestParam(required=false) Long localId,
            @RequestParam LocalDate desde, @RequestParam LocalDate hasta,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        return reportes.platos(usuario, localId, desde, hasta, page, size);
    }
}
