package com.chitgo.usuarios.aplicacion.dto;

import java.util.List;

/**
 * Respuesta de GET /public/staff/{tokenStaff}: la lista del login con PIN. Es pública, así que lleva solo el
 * nombre del local y, de cada usuario, el id, el nombre y si le pide la contraseña.
 */
public record StaffDto(String nombreLocal, List<UsuarioDeStaffDto> usuarios) {

    /**
     * @param pideContrasena true solo para los mozos (RF-13): sin la cookie de dispositivo, el front lo manda
     *                       directo a usuario y contraseña, sin pasar por el PIN (ST-37). Caja y Cocina, al PIN.
     */
    public record UsuarioDeStaffDto(Long id, String nombre, boolean pideContrasena) {
    }
}
