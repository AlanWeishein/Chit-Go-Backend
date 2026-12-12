package com.chitgo.usuarios.infraestructura.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.chitgo.usuarios.aplicacion.AccesosDelLocalService;
import com.chitgo.usuarios.aplicacion.AccesosDelLocalService.AccesosDelLocal;
import com.chitgo.usuarios.aplicacion.ConfiguracionDelLocalService;
import com.chitgo.usuarios.aplicacion.ConfiguracionDelLocalService.ConfiguracionDelLocal;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;

/**
 * El local del Admin (ST-43): el T de inactividad de P-34 (CU-30, solo el Admin) y los accesos de staff y caja
 * (RF-13), que también ve el Gerente/Dueño por {@code /gerente/local/accesos}. Sin lógica de negocio.
 */
@RestController
@RequestMapping("/api/v1/admin/local")
@Tag(name = "Admin: local", description = "El tiempo de inactividad (T) y los accesos de staff y caja (P-34).")
public class LocalAdminController {

    private final ConfiguracionDelLocalService configuracion;
    private final AccesosDelLocalService accesos;

    public LocalAdminController(ConfiguracionDelLocalService configuracion, AccesosDelLocalService accesos) {
        this.configuracion = configuracion;
        this.accesos = accesos;
    }

    @GetMapping("/config")
    @Operation(summary = "Devuelve el tiempo de inactividad del local",
            description = "Permiso local.configurar (P-34).")
    @PreAuthorize("hasAuthority('local.configurar')")
    public ConfiguracionDelLocal config(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return configuracion.consultar(usuario);
    }

    @PutMapping("/config")
    @Operation(summary = "Cambia el tiempo de inactividad del local",
            description = "Permiso local.configurar. Entre 5 y 60 minutos; vale desde el próximo request de cada "
                    + "sesión.")
    @PreAuthorize("hasAuthority('local.configurar')")
    public ConfiguracionDelLocal cambiarConfig(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @RequestBody ConfiguracionDelLocalRequest cuerpo) {
        return configuracion.cambiar(usuario, cuerpo.minutosInactividadSesion());
    }

    @GetMapping("/accesos")
    @Operation(summary = "Devuelve el token de staff del local",
            description = "Permiso local.ver_accesos. Con él, el front arma el QR de staff y el link de caja (RF-13).")
    @PreAuthorize("hasAuthority('local.ver_accesos')")
    public AccesosDelLocal accesos(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return accesos.delAdmin(usuario);
    }
}
