package com.chitgo.usuarios.aplicacion;

import java.time.Duration;

/**
 * Lo que devuelve un login y la renovación de cada request: el token y su duración, para la cookie. Los datos de
 * la sesión no van en la respuesta del login: el front los pide a GET /auth/sesion (ST-46).
 */
public record ResultadoDeIngreso(String token, Duration duracion) {
}
