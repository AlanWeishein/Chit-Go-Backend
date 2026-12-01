package com.chitgo.pedidos.aplicacion;

import static com.chitgo.pruebas.Entidades.con;
import static com.chitgo.pruebas.Entidades.conId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import com.chitgo.compartido.dominio.AccesoDenegadoException;
import com.chitgo.compartido.dominio.ReglaDeNegocioException;
import com.chitgo.compartido.dominio.RelojDePrueba;
import com.chitgo.pedidos.dominio.ClienteSesion;
import com.chitgo.pedidos.dominio.Cuenta;
import com.chitgo.pedidos.dominio.EventoTiempoReal;
import com.chitgo.pedidos.dominio.Mesa;
import com.chitgo.pedidos.dominio.TipoEvento;
import com.chitgo.pedidos.dominio.puertos.ClienteSesionRepository;
import com.chitgo.pedidos.dominio.puertos.MesaRepository;
import com.chitgo.pedidos.dominio.puertos.PublicadorDeEventos;
import com.chitgo.pedidos.dominio.puertos.SesionesConectadas;

/** ST-36: el anfitrión se va y el rol pasa a la sesión conectada más vieja de la cuenta. */
class SalirDeLaMesaServiceTest {

    private static final Instant AHORA = Instant.parse("2026-12-01T20:00:00Z");
    private static final Instant T1 = Instant.parse("2026-12-01T19:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-01T19:10:00Z");
    private static final Instant T3 = Instant.parse("2026-12-01T19:20:00Z");

    private final MesaRepository mesas = mock(MesaRepository.class);
    private final ClienteSesionRepository sesiones = mock(ClienteSesionRepository.class);
    private final SesionesConectadas conectadas = mock(SesionesConectadas.class);
    private final PublicadorDeEventos eventos = mock(PublicadorDeEventos.class);
    private final Mesa mesa = conId(new Mesa(1L, "1", "qr-1"), 3L);
    private final Cuenta cuenta = conId(new Cuenta(1L, mesa, 5L, AHORA), 7L);
    private SalirDeLaMesaService servicio;

    private ClienteSesion anfitrion;
    private ClienteSesion segunda;
    private ClienteSesion tercera;

    @BeforeEach
    void preparar() {
        servicio = new SalirDeLaMesaService(mesas, sesiones, conectadas, eventos, new RelojDePrueba(AHORA));
        anfitrion = sesion("t-anfitrion", 10L, T1, true);
        segunda = sesion("t-segunda", 11L, T2, false);
        tercera = sesion("t-tercera", 12L, T3, false);
        when(mesas.buscarPorTokenDeSesionParaSalir(any())).thenReturn(Optional.of(mesa));
        when(sesiones.buscarPorToken("t-anfitrion")).thenReturn(Optional.of(anfitrion));
        when(sesiones.buscarPorToken("t-segunda")).thenReturn(Optional.of(segunda));
        when(sesiones.buscarPorToken("t-tercera")).thenReturn(Optional.of(tercera));
        when(sesiones.listarDeLaCuenta(7L)).thenReturn(List.of(anfitrion, segunda, tercera));
    }

    private ClienteSesion sesion(String token, Long id, Instant creadoEn, boolean anfitrion) {
        return con(conId(new ClienteSesion(1L, cuenta, token, anfitrion), id), "creadoEn", creadoEn);
    }

    private void conectadas(String... tokens) {
        for (String token : tokens) {
            when(conectadas.estaConectada(token)).thenReturn(true);
        }
    }

    @Test
    void con_tres_sesiones_conectadas_el_rol_pasa_a_la_mas_vieja_de_las_otras_dos() {
        conectadas("t-anfitrion", "t-segunda", "t-tercera");

        servicio.salir("t-anfitrion");

        assertFalse(anfitrion.isEsIniciador());
        assertTrue(segunda.isEsIniciador());
        assertFalse(tercera.isEsIniciador());
        verify(sesiones).guardar(anfitrion);
        verify(sesiones).guardar(segunda);
    }

    @Test
    void si_la_mas_vieja_no_esta_conectada_el_rol_pasa_a_la_siguiente() {
        conectadas("t-anfitrion", "t-tercera");

        servicio.salir("t-anfitrion");

        assertFalse(anfitrion.isEsIniciador());
        assertFalse(segunda.isEsIniciador());
        assertTrue(tercera.isEsIniciador());
    }

    @Test
    void la_propia_sesion_no_cuenta_aunque_sea_la_mas_vieja_y_este_conectada() {
        // El anfitrión (T1) es la más vieja y está conectado: igual el rol va a otra.
        conectadas("t-anfitrion", "t-tercera");

        servicio.salir("t-anfitrion");

        assertTrue(tercera.isEsIniciador());
        assertFalse(anfitrion.isEsIniciador());
    }

    @Test
    void con_el_mismo_creadoEn_gana_la_de_menor_id() {
        // Las dos conectadas empatan en creadoEn; la lista llega con la de mayor id primero a propósito.
        ClienteSesion empateAlta = sesion("t-empate-alta", 21L, T2, false);
        ClienteSesion empateBaja = sesion("t-empate-baja", 20L, T2, false);
        when(sesiones.listarDeLaCuenta(7L)).thenReturn(List.of(anfitrion, empateAlta, empateBaja));
        conectadas("t-empate-alta", "t-empate-baja");

        servicio.salir("t-anfitrion");

        assertTrue(empateBaja.isEsIniciador());
        assertFalse(empateAlta.isEsIniciador());
    }

    @Test
    void si_solo_hay_una_sesion_da_409_y_no_cambia_nada() {
        when(sesiones.listarDeLaCuenta(7L)).thenReturn(List.of(anfitrion));
        conectadas("t-anfitrion");

        ReglaDeNegocioException e = assertThrows(ReglaDeNegocioException.class, () -> servicio.salir("t-anfitrion"));

        assertEquals(SalirDeLaMesaService.NADIE_CONECTADO, e.getMessage());
        assertTrue(anfitrion.isEsIniciador());
        verify(sesiones, never()).guardar(any());
        verifyNoInteractions(eventos);
    }

    @Test
    void si_nadie_mas_esta_conectado_da_409_el_anfitrion_sigue_y_no_hay_evento() {
        conectadas("t-anfitrion");

        ReglaDeNegocioException e = assertThrows(ReglaDeNegocioException.class, () -> servicio.salir("t-anfitrion"));

        assertEquals(SalirDeLaMesaService.NADIE_CONECTADO, e.getMessage());
        assertTrue(anfitrion.isEsIniciador());
        assertFalse(segunda.isEsIniciador());
        assertFalse(tercera.isEsIniciador());
        verify(sesiones, never()).guardar(any());
        verifyNoInteractions(eventos);
    }

    @Test
    void un_lector_no_puede_irse_da_403_y_nada_cambia() {
        conectadas("t-anfitrion", "t-segunda", "t-tercera");

        AccesoDenegadoException e = assertThrows(AccesoDenegadoException.class, () -> servicio.salir("t-segunda"));

        assertEquals(SalirDeLaMesaService.SOLO_EL_ANFITRION, e.getMessage());
        assertTrue(anfitrion.isEsIniciador());
        assertFalse(segunda.isEsIniciador());
        verify(sesiones, never()).guardar(any());
        verifyNoInteractions(eventos);
    }

    @Test
    void un_token_que_no_existe_o_vacio_da_403_igual_que_en_el_estado_de_sesion() {
        when(mesas.buscarPorTokenDeSesionParaSalir("desconocido")).thenReturn(Optional.empty());
        when(mesas.buscarPorTokenDeSesionParaSalir("")).thenReturn(Optional.empty());

        AccesoDenegadoException e = assertThrows(AccesoDenegadoException.class,
                () -> servicio.salir("desconocido"));
        assertEquals(SalirDeLaMesaService.SESION_NO_VALIDA, e.getMessage());
        assertThrows(AccesoDenegadoException.class, () -> servicio.salir(null));
        assertThrows(AccesoDenegadoException.class, () -> servicio.salir(""));
        verify(sesiones, never()).guardar(any());
        verifyNoInteractions(eventos);
    }

    @Test
    void con_la_cuenta_cerrada_da_409_con_el_mensaje_de_cuenta_cerrada() {
        con(cuenta, "estado", com.chitgo.pedidos.dominio.EstadoCuenta.CERRADA);
        conectadas("t-anfitrion", "t-segunda");

        ReglaDeNegocioException e = assertThrows(ReglaDeNegocioException.class, () -> servicio.salir("t-anfitrion"));

        assertEquals(SalirDeLaMesaService.CUENTA_CERRADA, e.getMessage());
        assertTrue(anfitrion.isEsIniciador());
        verify(sesiones, never()).guardar(any());
        verifyNoInteractions(eventos);
    }

    @Test
    void el_orden_de_errores_lector_gana_a_cuenta_cerrada_y_cuenta_cerrada_gana_a_nadie_conectado() {
        con(cuenta, "estado", com.chitgo.pedidos.dominio.EstadoCuenta.CERRADA);
        // Nadie conectado y cuenta cerrada: el anfitrión recibe el de cuenta cerrada.
        ReglaDeNegocioException cerrada = assertThrows(ReglaDeNegocioException.class,
                () -> servicio.salir("t-anfitrion"));
        assertEquals(SalirDeLaMesaService.CUENTA_CERRADA, cerrada.getMessage());
        // Un lector con la cuenta cerrada recibe 403, no 409.
        assertThrows(AccesoDenegadoException.class, () -> servicio.salir("t-segunda"));
    }

    @Test
    void el_evento_llega_a_todas_las_sesiones_de_la_cuenta_con_su_cuenta_y_mesa() {
        conectadas("t-segunda");

        servicio.salir("t-anfitrion");

        ArgumentCaptor<EventoTiempoReal> evento = ArgumentCaptor.forClass(EventoTiempoReal.class);
        ArgumentCaptor<String> tokens = ArgumentCaptor.forClass(String.class);
        verify(eventos, org.mockito.Mockito.times(3)).aCliente(tokens.capture(), evento.capture());
        // También al que se va y a la que no está conectada: cada celular vuelve a pedir su estado.
        assertEquals(List.of("t-anfitrion", "t-segunda", "t-tercera"), tokens.getAllValues());
        assertTrue(evento.getAllValues().stream().allMatch(e -> e.tipo() == TipoEvento.CAMBIO_DE_ANFITRION
                && e.cuentaId().equals(7L) && e.mesaId().equals(3L) && e.pedidoId() == null
                && e.ocurridoEn().equals(AHORA.toString())));
        verify(eventos, never()).aCaja(any(), any());
    }

    @Test
    void el_evento_no_va_a_sesiones_que_no_son_de_la_cuenta() {
        Cuenta otra = conId(new Cuenta(1L, mesa, 5L, AHORA), 99L);
        ClienteSesion deOtra = conId(new ClienteSesion(1L, otra, "t-de-otra", true), 50L);
        when(sesiones.listarDeLaCuenta(99L)).thenReturn(List.of(deOtra));
        conectadas("t-segunda", "t-de-otra");

        servicio.salir("t-anfitrion");

        verify(eventos, never()).aCliente(org.mockito.ArgumentMatchers.eq("t-de-otra"), any());
    }

    @Test
    void bloquea_la_mesa_antes_de_leer_la_sesion() {
        conectadas("t-segunda");

        servicio.salir("t-anfitrion");

        InOrder orden = inOrder(mesas, sesiones);
        orden.verify(mesas).buscarPorTokenDeSesionParaSalir("t-anfitrion");
        orden.verify(sesiones).buscarPorToken("t-anfitrion");
    }

    @Test
    void dos_me_voy_seguidos_el_segundo_ya_es_de_un_lector_y_da_403_sin_otro_evento() {
        conectadas("t-segunda");
        servicio.salir("t-anfitrion");
        org.mockito.Mockito.clearInvocations(eventos, sesiones);

        assertThrows(AccesoDenegadoException.class, () -> servicio.salir("t-anfitrion"));

        verify(sesiones, never()).guardar(any());
        verifyNoInteractions(eventos);
        assertTrue(segunda.isEsIniciador());
    }
}
