package com.chitgo.usuarios.aplicacion;

/**
 * Lo que devuelve el login del mozo con contraseña: el token de dispositivo va a su cookie, y el ingreso es el
 * mismo que el de cualquier login (la cookie de sesión y la sesión en el cuerpo).
 */
public record ResultadoDeHabilitacion(String tokenDeDispositivo, ResultadoDeIngreso ingreso) {
}
