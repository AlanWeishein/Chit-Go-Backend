package com.chitgo.usuarios.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.chitgo.compartido.dominio.SolicitudInvalidaException;

/** El rango del T de inactividad (CU-30, ST-43): de 5 a 60 minutos, con los dos bordes adentro. */
class LocalTest {

    private final Local local = new Local(1L, "La Esquina", null, "token");

    @ParameterizedTest
    @ValueSource(ints = {5, 15, 60})
    void aceptaDeCincoASesentaMinutos(int minutos) {
        local.cambiarMinutosInactividad(minutos);

        assertThat(local.getMinutosInactividadSesion()).isEqualTo((short) minutos);
    }

    @ParameterizedTest
    @ValueSource(ints = {4, 61, 0, -1, 70000})
    void fueraDelRangoDa400YNoCambia(int minutos) {
        assertThatThrownBy(() -> local.cambiarMinutosInactividad(minutos))
                .isInstanceOf(SolicitudInvalidaException.class)
                .hasMessage("El tiempo de inactividad tiene que ser un número entero de 5 a 60 minutos");
        assertThat(local.getMinutosInactividadSesion()).isEqualTo((short) 10);
    }
}
