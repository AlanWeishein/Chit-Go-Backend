package com.chitgo.menu.infraestructura.web;

import java.util.List;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.chitgo.menu.aplicacion.GestionarEtiquetasService;
import com.chitgo.menu.aplicacion.dto.EtiquetaAdminDto;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;

/** HU-12, pantalla P-14. Sesión de Admin: sin sesión responde 401 y sin el permiso, 403. Sin lógica de negocio. */
@RestController
@RequestMapping("/api/v1/admin/etiquetas")
@Tag(name = "Admin: carta", description = "Categorías, etiquetas y platos de la carta, con sus fotos (P-14).")
public class EtiquetasAdminController {

    private final GestionarEtiquetasService etiquetas;

    public EtiquetasAdminController(GestionarEtiquetasService etiquetas) {
        this.etiquetas = etiquetas;
    }

    @GetMapping
    @Operation(summary = "Lista las etiquetas de alérgenos del local",
            description = "Permiso menu.gestionar. Por nombre.")
    @PreAuthorize("hasAuthority('menu.gestionar')")
    public List<EtiquetaAdminDto> listar(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return etiquetas.listar(usuario);
    }

    @PostMapping
    @Operation(summary = "Crea una etiqueta",
            description = "Permiso menu.gestionar. Si ya hay una con ese nombre en el local, da 409.")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('menu.gestionar')")
    public EtiquetaAdminDto crear(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody EtiquetaRequest cuerpo) {
        return etiquetas.crear(usuario, cuerpo.nombre());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Renombra una etiqueta",
            description = "Permiso menu.gestionar. Si otra etiqueta del local ya tiene ese nombre, da 409; una de "
                    + "otro local da 404.")
    @PreAuthorize("hasAuthority('menu.gestionar')")
    public EtiquetaAdminDto renombrar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @PathVariable("id") Long id, @Valid @RequestBody EtiquetaRequest cuerpo) {
        return etiquetas.renombrar(usuario, id, cuerpo.nombre());
    }

    /** La etiqueta se va también de los platos que la tenían. */
    @DeleteMapping("/{id}")
    @Operation(summary = "Borra una etiqueta",
            description = "Permiso menu.gestionar. Se va también de los platos que la tenían.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('menu.gestionar')")
    public void borrar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id) {
        etiquetas.borrar(usuario, id);
    }
}
