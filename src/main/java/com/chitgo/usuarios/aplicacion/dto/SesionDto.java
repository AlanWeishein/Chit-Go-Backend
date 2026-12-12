package com.chitgo.usuarios.aplicacion.dto;

import java.time.Instant;

/**
 * Respuesta de GET /auth/sesion: quién está logueado, para que el front elija la pantalla. Los logins no la
 * devuelven: responden 204 y dejan solo la cookie HttpOnly con el JWT, que el JavaScript no puede leer. No trae
 * nada que dé acceso: los permisos los decide el back con el token.
 *
 * @param local                NULL para el Gerente/Dueño
 * @param contrasenaProvisoria el mozo todavía tiene la contraseña del alta: con debeCambiarCredencial, el front
 *                             le muestra P-32b (decidido el 20/10, punto 10). Después de un blanqueo de PIN va
 *                             en FALSE. Sale de la base, no del token.
 */
public record SesionDto(String nombre, String rol, LocalDeSesionDto local, boolean debeCambiarCredencial,
        boolean contrasenaProvisoria, Instant expiraEn) {

    public record LocalDeSesionDto(Long id, String nombre) {
    }
}
