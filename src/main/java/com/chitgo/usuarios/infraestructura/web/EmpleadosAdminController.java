package com.chitgo.usuarios.infraestructura.web;

import java.util.List;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.chitgo.usuarios.aplicacion.GestionarEmpleadosService;
import com.chitgo.usuarios.aplicacion.dto.AusenciaDto;
import com.chitgo.usuarios.aplicacion.dto.DatosDeTurno;
import com.chitgo.usuarios.aplicacion.dto.EmpleadoDetalleDto;
import com.chitgo.usuarios.aplicacion.dto.EmpleadoResumenDto;
import com.chitgo.compartido.aplicacion.PaginaDto;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;

/**
 * HU-14, pantallas P-16 y P-23. Sesión de Admin: sin sesión responde 401 y sin el permiso, 403. Sin lógica de
 * negocio.
 */
@RestController
@RequestMapping("/api/v1/admin/empleados")
@Tag(name = "Admin: empleados",
        description = "Alta, edición y baja del personal, blanqueo de PIN, turnos, mesas del mozo y ausencias (P-16, P-23).")
public class EmpleadosAdminController {

    private final GestionarEmpleadosService empleados;

    public EmpleadosAdminController(GestionarEmpleadosService empleados) {
        this.empleados = empleados;
    }

    @GetMapping
    @Operation(summary = "Lista los empleados del local",
            description = "Permiso empleado.gestionar (P-16). Paginado, por nombre, con los dados de baja.")
    @PreAuthorize("hasAuthority('empleado.gestionar')")
    public PaginaDto<EmpleadoResumenDto> listar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return empleados.listar(usuario, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Devuelve el detalle de un empleado",
            description = "Permiso empleado.gestionar (P-23). Con turnos, mesas y ausencias. Uno de otro local da 404.")
    @PreAuthorize("hasAuthority('empleado.gestionar')")
    public EmpleadoDetalleDto detalle(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable("id") Long id) {
        return empleados.detalle(usuario, id);
    }

    @PostMapping
    @Operation(summary = "Da de alta un Mozo, Caja o Cocina",
            description = "Permiso empleado.gestionar. Nace con la credencial provisoria. Si el usuario del mozo ya "
                    + "existe en el local, da 409.")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('empleado.gestionar')")
    public EmpleadoDetalleDto crear(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody AltaDeEmpleadoRequest cuerpo) {
        return empleados.crear(usuario, cuerpo.aDatos());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Cambia el nombre del empleado y, si es mozo, su usuario",
            description = "Permiso empleado.gestionar. El rol, el PIN y la contraseña no cambian. Un dado de baja o un "
                    + "usuario repetido da 409.")
    @PreAuthorize("hasAuthority('empleado.gestionar')")
    public EmpleadoDetalleDto editar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable("id") Long id, @Valid @RequestBody EdicionDeEmpleadoRequest cuerpo) {
        return empleados.editar(usuario, id, cuerpo.aDatos());
    }

    /** Baja lógica. Darlo de baja dos veces responde lo mismo. */
    @DeleteMapping("/{id}")
    @Operation(summary = "Da de baja a un empleado",
            description = "Permiso empleado.gestionar. Baja lógica: darlo de baja dos veces responde lo mismo.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('empleado.gestionar')")
    public void darDeBaja(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id) {
        empleados.darDeBaja(usuario, id);
    }

    /** Blanquea el PIN: el nuevo es provisorio y levanta el bloqueo (CP-10-06). Responde el detalle. */
    @PostMapping("/{id}/pin")
    @Operation(summary = "Blanquea el PIN de un empleado",
            description = "Permiso empleado.gestionar. El PIN nuevo es provisorio y levanta el bloqueo (CP-10-06). Un "
                    + "dado de baja da 409.")
    @PreAuthorize("hasAuthority('empleado.gestionar')")
    public EmpleadoDetalleDto blanquearPin(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable("id") Long id, @Valid @RequestBody BlanqueoDePinRequest cuerpo) {
        return empleados.blanquearPin(usuario, id, cuerpo.pin());
    }

    /** Reemplaza la plantilla semanal entera. La lista vacía lo deja sin turnos. */
    @PutMapping("/{id}/turnos")
    @Operation(summary = "Reemplaza los turnos semanales de un empleado",
            description = "Permiso empleado.gestionar. La lista vacía lo deja sin turnos. Un dado de baja da 409.")
    @PreAuthorize("hasAuthority('empleado.gestionar')")
    public EmpleadoDetalleDto reemplazarTurnos(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable("id") Long id, @RequestBody List<TurnoRequest> cuerpo) {
        List<DatosDeTurno> turnos = cuerpo == null ? null
                : cuerpo.stream().map(t -> t == null ? null : t.aDatos()).toList();
        return empleados.reemplazarTurnos(usuario, id, turnos);
    }

    /** Reemplaza las mesas del mozo. La lista vacía lo deja sin mesas. */
    @PutMapping("/{id}/mesas")
    @Operation(summary = "Reemplaza las mesas de un mozo",
            description = "Permiso empleado.gestionar. La lista vacía lo deja sin mesas; una mesa de otro local da "
                    + "404.")
    @PreAuthorize("hasAuthority('empleado.gestionar')")
    public EmpleadoDetalleDto reemplazarMesas(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable("id") Long id, @RequestBody MesasRequest cuerpo) {
        return empleados.reemplazarMesas(usuario, id, cuerpo.mesaIds());
    }

    @GetMapping("/{id}/ausencias")
    @Operation(summary = "Lista las ausencias de un empleado",
            description = "Permiso empleado.gestionar. De la más nueva a la más vieja.")
    @PreAuthorize("hasAuthority('empleado.gestionar')")
    public List<AusenciaDto> ausencias(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable("id") Long id) {
        return empleados.ausencias(usuario, id);
    }

    @PostMapping("/{id}/ausencias")
    @Operation(summary = "Carga una ausencia",
            description = "Permiso empleado.gestionar. Con o sin fecha de vuelta. Un dado de baja da 409.")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('empleado.gestionar')")
    public AusenciaDto cargarAusencia(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable("id") Long id, @RequestBody AusenciaRequest cuerpo) {
        return empleados.cargarAusencia(usuario, id, cuerpo.aDatos());
    }

    /** Termina la ausencia o cambia su fecha de vuelta. Una que ya empezó no se borra. */
    @PatchMapping("/{id}/ausencias/{ausenciaId}")
    @Operation(summary = "Termina una ausencia o cambia su fecha de vuelta",
            description = "Permiso empleado.gestionar. Una que ya empezó no se borra: se termina con esto.")
    @PreAuthorize("hasAuthority('empleado.gestionar')")
    public AusenciaDto cambiarFinDeAusencia(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable("id") Long id, @PathVariable("ausenciaId") Long ausenciaId,
            @RequestBody FinDeAusenciaRequest cuerpo) {
        return empleados.cambiarFinDeAusencia(usuario, id, ausenciaId, cuerpo.hasta());
    }

    /** Borra una ausencia que empieza hoy o más adelante. Una que ya empezó da 409: se termina con el PATCH. */
    @DeleteMapping("/{id}/ausencias/{ausenciaId}")
    @Operation(summary = "Borra una ausencia que todavía no empezó",
            description = "Permiso empleado.gestionar. Si ya empezó responde 409: se termina con el PATCH.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('empleado.gestionar')")
    public void borrarAusencia(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
            @PathVariable("ausenciaId") Long ausenciaId) {
        empleados.borrarAusencia(usuario, id, ausenciaId);
    }
}
