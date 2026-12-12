package com.chitgo.usuarios.infraestructura.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.chitgo.usuarios.aplicacion.AccesosDelLocalService;
import com.chitgo.usuarios.aplicacion.AccesosDelLocalService.AccesosDelLocal;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;

/**
 * HU-16 (ST-43): los accesos de staff y caja del local del Gerente/Dueño, solo lectura. Misma respuesta que
 * {@code /admin/local/accesos}. El local sale del propietario. Sin lógica de negocio.
 */
@RestController
@RequestMapping("/api/v1/gerente/local")
@PreAuthorize("hasAuthority('local.ver_accesos')")
@Tag(name = "Gerente/Dueño", description = "Los Admins del local, y la consulta de reportes, auditoría y accesos.")
public class LocalGerenteController {

    private final AccesosDelLocalService accesos;

    public LocalGerenteController(AccesosDelLocalService accesos) {
        this.accesos = accesos;
    }

    @GetMapping("/accesos")
    @Operation(summary = "Devuelve el token de staff del local",
            description = "Solo lectura, para el Gerente/Dueño (permiso local.ver_accesos). Misma respuesta que "
                    + "/admin/local/accesos; el Admin recibe 403.")
    public AccesosDelLocal accesos(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return accesos.delGerente(usuario);
    }
}
