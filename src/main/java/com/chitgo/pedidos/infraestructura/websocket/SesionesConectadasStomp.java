package com.chitgo.pedidos.infraestructura.websocket;

import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.stereotype.Component;

import com.chitgo.pedidos.dominio.puertos.SesionesConectadas;

/**
 * Adaptador de STOMP del puerto SesionesConectadas. El nombre del Principal de cada conexión es el token de
 * sesión. Límite: el registro vive en la memoria de un solo back; con más de una instancia hay que revisarlo.
 */
@Component
class SesionesConectadasStomp implements SesionesConectadas {

    private final SimpUserRegistry registro;

    SesionesConectadasStomp(SimpUserRegistry registro) {
        this.registro = registro;
    }

    @Override
    public boolean estaConectada(String tokenSesion) {
        return tokenSesion != null && registro.getUser(tokenSesion) != null;
    }
}
