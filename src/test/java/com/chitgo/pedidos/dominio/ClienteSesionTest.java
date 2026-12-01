package com.chitgo.pedidos.dominio;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** ST-36: la marca de anfitrión ya no es fija. */
class ClienteSesionTest {

    @Test
    void un_lector_pasa_a_anfitrion_y_el_anfitrion_deja_de_serlo() {
        ClienteSesion sesion = new ClienteSesion(1L, null, "token", false);

        sesion.pasarAnfitrion();
        assertTrue(sesion.isEsIniciador());

        sesion.dejarDeSerAnfitrion();
        assertFalse(sesion.isEsIniciador());
    }

    @Test
    void repetir_el_cambio_no_rompe_nada() {
        ClienteSesion sesion = new ClienteSesion(1L, null, "token", true);

        sesion.pasarAnfitrion();
        assertTrue(sesion.isEsIniciador());

        sesion.dejarDeSerAnfitrion();
        sesion.dejarDeSerAnfitrion();
        assertFalse(sesion.isEsIniciador());
    }
}
