package com.chitgo.pedidos.dominio.puertos;

/** Dice qué celulares tienen abierta la conexión de tiempo real. Lo implementa el adaptador de STOMP. */
public interface SesionesConectadas {

    /** Si el celular de ese token está conectado a este back en este momento. */
    boolean estaConectada(String tokenSesion);
}
