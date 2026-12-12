package com.chitgo.usuarios.infraestructura.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.chitgo.usuarios.aplicacion.ConsultarStaffService;
import com.chitgo.usuarios.aplicacion.dto.StaffDto;

/** Pública: la abre el QR de staff, antes del login. */
@RestController
@RequestMapping("/api/v1/public/staff")
@Tag(name = "Autenticación",
        description = "El login del personal (email, mozo, PIN), el primer ingreso, la sesión, el logout y el QR de staff.")
public class StaffController {

    private final ConsultarStaffService consultarStaff;

    public StaffController(ConsultarStaffService consultarStaff) {
        this.consultarStaff = consultarStaff;
    }

    @GetMapping("/{tokenStaff}")
    @Operation(summary = "Lista el personal que entra con PIN",
            description = "Público: lo abre el QR de staff antes del login (P-04, P-22). No salen los dados de baja ni "
                    + "quien tiene una ausencia hoy.")
    public StaffDto staff(@PathVariable String tokenStaff) {
        return consultarStaff.consultar(tokenStaff);
    }
}
