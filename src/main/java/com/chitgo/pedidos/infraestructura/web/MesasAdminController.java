package com.chitgo.pedidos.infraestructura.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import com.chitgo.compartido.aplicacion.PaginaDto;
import com.chitgo.pedidos.aplicacion.GestionarMesasService;
import com.chitgo.pedidos.aplicacion.dto.MesaAdminDto;
import com.chitgo.pedidos.aplicacion.dto.MesasResumenDto;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;

@RestController
@RequestMapping("/api/v1/admin/mesas")
@PreAuthorize("hasAuthority('mesa.gestionar')")
@Tag(name = "Admin: mesas",
        description = "Las mesas del local: alta, edición, inhabilitación, baja, el resumen y su QR.")
public class MesasAdminController {
    private final GestionarMesasService mesas;

    public MesasAdminController(GestionarMesasService mesas) { this.mesas = mesas; }

    /** Con {@code mesaId}, la página donde cae esa mesa (ST-42): {@code page} se ignora. */
    @GetMapping
    @Operation(summary = "Lista las mesas activas del local",
            description = "Permiso mesa.gestionar (P-15). Paginado; con mesaId devuelve la página donde cae esa mesa "
                    + "e ignora page.")
    public PaginaDto<MesaAdminDto> listar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @RequestParam(required = false) Long mesaId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return mesas.listar(usuario, mesaId, page, size);
    }

    /** Spring prefiere esta ruta literal a /{id}, como /admin/categorias/orden. */
    @GetMapping("/resumen")
    @Operation(summary = "Devuelve el resumen de las mesas del local",
            description = "Permiso mesa.gestionar. Para la bajada de P-15 y la tarjeta del Dashboard.")
    public MesasResumenDto resumen(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return mesas.resumen(usuario);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Devuelve el detalle de una mesa",
            description = "Permiso mesa.gestionar. Una de otro local o dada de baja da 404.")
    public MesaAdminDto detalle(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id) {
        return mesas.detalle(usuario, id);
    }

    @PostMapping
    @Operation(summary = "Da de alta una mesa",
            description = "Permiso mesa.gestionar. Si el número ya existe en el local, da 409.")
    @ResponseStatus(HttpStatus.CREATED)
    public MesaAdminDto crear(@AuthenticationPrincipal UsuarioAutenticado usuario, @Valid @RequestBody Numero cuerpo) {
        return mesas.crear(usuario, cuerpo.numero());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Cambia el número de una mesa",
            description = "Permiso mesa.gestionar. Si el número ya existe en el local, da 409.")
    public MesaAdminDto editar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id,
            @Valid @RequestBody Numero cuerpo) { return mesas.editar(usuario, id, cuerpo.numero()); }

    @PatchMapping("/{id}/inhabilitada")
    @Operation(summary = "Inhabilita o habilita una mesa",
            description = "Permiso mesa.gestionar. Con una cuenta sin cerrar no se puede inhabilitar: da 409.")
    public MesaAdminDto disponibilidad(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id,
            @Valid @RequestBody Disponibilidad cuerpo) {
        return mesas.disponibilidad(usuario, id, cuerpo.inhabilitada(), cuerpo.motivo());
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Da de baja una mesa",
            description = "Permiso mesa.gestionar. Con una cuenta sin cerrar da 409; darla de baja dos veces "
                    + "responde lo mismo.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void baja(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id) {
        mesas.darDeBaja(usuario, id);
    }

    @GetMapping(value = "/{id}/qr", produces = MediaType.IMAGE_PNG_VALUE)
    @Operation(summary = "Devuelve el QR de una mesa en PNG",
            description = "Permiso mesa.gestionar. Una de otro local o dada de baja da 404.")
    public ResponseEntity<byte[]> qr(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable Long id) {
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                .header("Content-Disposition", "inline; filename=mesa-" + id + ".png")
                .contentType(MediaType.IMAGE_PNG).body(QrDeMesa.png(mesas.detalle(usuario, id).tokenQr()));
    }

    public record Numero(@NotBlank @Size(max = 20) String numero) { }
    public record Disponibilidad(@NotNull Boolean inhabilitada, @Size(max = 255) String motivo) { }
}
