package com.chitgo.pedidos.infraestructura.web;

import static com.chitgo.pruebas.CsrfReal.csrfReal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.chitgo.pedidos.dominio.EventoTiempoReal;
import com.chitgo.pedidos.dominio.TipoEvento;
import com.chitgo.pedidos.dominio.puertos.SesionesConectadas;

/**
 * ST-36 de punta a punta: POST /public/sesion/salir contra el MySQL del Compose y la seed, sin
 * {@code @Transactional} (cada request confirma su transacción). Quién está conectado al WebSocket lo decide el test
 * (el puerto SesionesConectadas va con un mock). El evento sale por el PublicadorStomp de verdad y se mira en el
 * SimpMessagingTemplate espiado: como el envío espera al commit, que llegue acá es que la transacción se confirmó.
 * Las sesiones salen del QR de las mesas 1 y 2 de La Esquina; cada test borra lo que dejó.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class MeVoyTest {

    private static final String MESA_1 = "d4964b6b-fdae-4b4f-83e9-1c1e78a21723";
    private static final String MESA_2 = "7ac79c59-b48d-4db2-8365-5c6a6565d9f4";
    private static final String SALIR = "/api/v1/public/sesion/salir";
    private static final List<String> TABLAS = List.of(
            "registro_auditoria", "ticket", "item_pedido", "pedido", "cliente_sesion", "aviso", "cuenta");

    /** Una sesión de celular: su token y la cuenta a la que entró. */
    private record Celular(String token, Long cuentaId) {
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private SesionesConectadas conectadas;

    @MockitoSpyBean
    private SimpMessagingTemplate plantilla;

    private final Map<String, Long> ultimoIdAntes = new HashMap<>();

    @BeforeEach
    void anotarLoQueHabia() {
        for (String tabla : TABLAS) {
            ultimoIdAntes.put(tabla, jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) FROM " + tabla, Long.class));
        }
    }

    @AfterEach
    void dejarLaBaseComoEnLaSeed() {
        for (String tabla : TABLAS) {
            jdbc.update("DELETE FROM " + tabla + " WHERE id > ?", ultimoIdAntes.get(tabla));
        }
    }

    // --- El rol pasa

    @Test
    void conTresSesionesConectadasSeVaElAnfitrionYQuedaLaMasViejaDeLasOtrasDos() throws Exception {
        Celular a = escanear(MESA_1);
        Celular b = escanear(MESA_1);
        Celular c = escanear(MESA_1);
        antiguedad(a, b, c);
        conectados(a, b, c);

        salir(a).andExpect(status().isNoContent());

        assertThat(esAnfitrion(a)).isFalse();
        assertThat(esAnfitrion(b)).isTrue();
        assertThat(esAnfitrion(c)).isFalse();
        assertThat(anfitrionesDeLaCuenta(a)).isEqualTo(1);
    }

    @Test
    void siLaMasViejaNoEstaConectadaQuedaLaSiguiente() throws Exception {
        Celular a = escanear(MESA_1);
        Celular b = escanear(MESA_1);
        Celular c = escanear(MESA_1);
        antiguedad(a, b, c);
        conectados(a, c); // B es la más vieja de las otras dos, pero cerró la pestaña

        salir(a).andExpect(status().isNoContent());

        assertThat(esAnfitrion(b)).isFalse();
        assertThat(esAnfitrion(c)).isTrue();
    }

    @Test
    void conElMismoCreadoEnGanaLaDeMenorId() throws Exception {
        Celular a = escanear(MESA_1);
        Celular b = escanear(MESA_1);
        Celular c = escanear(MESA_1);
        Instant mismaHora = Instant.now().minusSeconds(60).truncatedTo(ChronoUnit.SECONDS);
        for (Celular celular : List.of(a, b, c)) {
            jdbc.update("UPDATE cliente_sesion SET creado_en = ? WHERE token_sesion = ?",
                    Timestamp.from(mismaHora), celular.token());
        }
        conectados(a, b, c);

        salir(a).andExpect(status().isNoContent());

        assertThat(esAnfitrion(b)).isTrue(); // B se creó antes que C: menor id
        assertThat(esAnfitrion(c)).isFalse();
    }

    // --- Nadie conectado

    @Test
    void siNadieMasEstaConectadoDa409YTodoSigueIgual() throws Exception {
        Celular a = escanear(MESA_1);
        Celular b = escanear(MESA_1);
        antiguedad(a, b);
        conectados(a); // B no está conectado

        salir(a).andExpect(status().isConflict());

        assertThat(esAnfitrion(a)).isTrue();
        assertThat(esAnfitrion(b)).isFalse();
        assertThat(cambiosDeAnfitrion()).isEmpty();
    }

    @Test
    void elAnfitrionSoloDa409YSigueSiendoAnfitrion() throws Exception {
        Celular a = escanear(MESA_1);
        conectados(a);

        salir(a).andExpect(status().isConflict());

        assertThat(esAnfitrion(a)).isTrue();
        assertThat(cambiosDeAnfitrion()).isEmpty();
    }

    // --- Quién puede salir

    @Test
    void unLectorLlamaASalirYDa403SinCambiarNada() throws Exception {
        Celular a = escanear(MESA_1);
        Celular b = escanear(MESA_1);
        antiguedad(a, b);
        conectados(a, b);

        salir(b).andExpect(status().isForbidden());

        assertThat(esAnfitrion(a)).isTrue();
        assertThat(esAnfitrion(b)).isFalse();
        assertThat(cambiosDeAnfitrion()).isEmpty();
    }

    @Test
    void unTokenQueNoExisteOSinTokenDa403() throws Exception {
        escanear(MESA_1);

        mvc.perform(post(SALIR).with(csrfReal(mvc)).header("X-Session-Token", UUID.randomUUID().toString()))
                .andExpect(status().isForbidden());
        mvc.perform(post(SALIR).with(csrfReal(mvc))).andExpect(status().isForbidden());
        // Lo mismo que /sesion/estado con un token que no existe.
        mvc.perform(get("/api/v1/public/sesion/estado").header("X-Session-Token", UUID.randomUUID().toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void conLaCuentaCerradaDa409YUnLectorSigueSiendo403() throws Exception {
        Celular a = escanear(MESA_1);
        Celular b = escanear(MESA_1);
        antiguedad(a, b);
        conectados(a, b);
        jdbc.update("UPDATE cuenta SET estado = 'CERRADA' WHERE id = ?", a.cuentaId());

        salir(a).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("La cuenta de esta mesa ya se cerró"));
        // Mismo mensaje que al pedir con la cuenta cerrada.
        enviarPedido(a, 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("La cuenta de esta mesa ya se cerró"));
        salir(b).andExpect(status().isForbidden());

        assertThat(esAnfitrion(a)).isTrue();
        assertThat(cambiosDeAnfitrion()).isEmpty();
    }

    @Test
    void dosMeVoySeguidosElSegundoYaEsDeUnLectorY403() throws Exception {
        Celular a = escanear(MESA_1);
        Celular b = escanear(MESA_1);
        antiguedad(a, b);
        conectados(a, b);

        salir(a).andExpect(status().isNoContent());
        Mockito.clearInvocations(plantilla);
        salir(a).andExpect(status().isForbidden());

        assertThat(esAnfitrion(b)).isTrue();
        assertThat(cambiosDeAnfitrion()).isEmpty();
    }

    // --- Después de irse

    @Test
    void elQueSeFueNoPuedeEnviarPedidosYElNuevoPuedeEnviarYPedirLaCuenta() throws Exception {
        Celular a = escanear(MESA_1);
        Celular b = escanear(MESA_1);
        antiguedad(a, b);
        conectados(a, b);

        salir(a).andExpect(status().isNoContent());

        enviarPedido(a, 1).andExpect(status().isForbidden());
        enviarPedido(b, 1).andExpect(status().isCreated());
        // Para pedir la cuenta no puede haber pedidos sin servir: se sirve por SQL, como en CierreDeCuentaTest.
        jdbc.update("UPDATE pedido SET estado = 'SERVIDO' WHERE cuenta_id = ?", b.cuentaId());
        mvc.perform(post("/api/v1/public/cuenta/solicitar").with(csrfReal(mvc)).header("X-Session-Token", b.token()))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT estado FROM cuenta WHERE id = ?", String.class, b.cuentaId()))
                .isEqualTo("SOLICITADA");
        // El que se fue tampoco puede pedir la cuenta.
        mvc.perform(post("/api/v1/public/cuenta/solicitar").with(csrfReal(mvc)).header("X-Session-Token", a.token()))
                .andExpect(status().isForbidden());
    }

    @Test
    void losPedidosYaMandadosSiguenEnLaCuentaConElMismoTotal() throws Exception {
        Celular a = escanear(MESA_1);
        Celular b = escanear(MESA_1);
        antiguedad(a, b);
        conectados(a, b);
        enviarPedido(a, 2).andExpect(status().isCreated());
        enviarPedido(a, 1).andExpect(status().isCreated());
        String antes = estado(a);
        Number totalAntes = JsonPath.read(antes, "$.total");
        assertThat(totalAntes.doubleValue()).isPositive();

        salir(a).andExpect(status().isNoContent());

        for (Celular quien : List.of(a, b)) {
            String despues = estado(quien);
            assertThat(((Number) JsonPath.read(despues, "$.total")).doubleValue()).isEqualTo(totalAntes.doubleValue());
            assertThat((List<?>) JsonPath.read(despues, "$.pedidos")).hasSize(2);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pedido WHERE cuenta_id = ?", Integer.class, a.cuentaId()))
                .isEqualTo(2);
        mvc.perform(get("/api/v1/public/sesion/estado").header("X-Session-Token", a.token()))
                .andExpect(jsonPath("$.esIniciador").value(false));
        mvc.perform(get("/api/v1/public/sesion/estado").header("X-Session-Token", b.token()))
                .andExpect(jsonPath("$.esIniciador").value(true));
    }

    @Test
    void elQueSeFueVuelveAEscanearConSuTokenYSigueDeLector() throws Exception {
        Celular a = escanear(MESA_1);
        Celular b = escanear(MESA_1);
        antiguedad(a, b);
        conectados(a, b);
        salir(a).andExpect(status().isNoContent());

        mvc.perform(post("/api/v1/public/mesas/" + MESA_1 + "/sesiones").with(csrfReal(mvc))
                        .header("X-Session-Token", a.token()))
                .andExpect(jsonPath("$.tokenSesion").value(a.token()))
                .andExpect(jsonPath("$.esIniciador").value(false));

        assertThat(esAnfitrion(a)).isFalse();
        assertThat(esAnfitrion(b)).isTrue();
    }

    // --- Cancelar

    @Test
    void elAnfitrionNuevoCancelaUnPedidoEnEsperaDelAnteriorYUnLectorNo() throws Exception {
        Celular a = escanear(MESA_1);
        Celular b = escanear(MESA_1);
        Celular c = escanear(MESA_1);
        antiguedad(a, b, c);
        conectados(a, b, c);
        Long pedidoId = pedidoDe(enviarPedido(a, 1).andExpect(status().isCreated()));
        salir(a).andExpect(status().isNoContent());

        // C (lector) y A (el que se fue, dueño del pedido) no pueden.
        cancelar(c, pedidoId).andExpect(status().isForbidden());
        cancelar(a, pedidoId).andExpect(status().isForbidden());
        assertThat(estadoDelPedido(pedidoId)).isEqualTo("PENDIENTE_APROBACION");

        cancelar(b, pedidoId).andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CANCELADO"));
        assertThat(estadoDelPedido(pedidoId)).isEqualTo("CANCELADO");
    }

    @Test
    void unAnfitrionNoCancelaElPedidoDeOtraCuenta() throws Exception {
        Celular a = escanear(MESA_1);
        Celular otro = escanear(MESA_2);
        Long pedidoDeA = pedidoDe(enviarPedido(a, 1).andExpect(status().isCreated()));

        cancelar(otro, pedidoDeA).andExpect(status().isForbidden());

        assertThat(estadoDelPedido(pedidoDeA)).isEqualTo("PENDIENTE_APROBACION");
    }

    // --- El evento

    @Test
    void elEventoLlegaATodasLasSesionesDeLaCuentaYANingunaDeOtra() throws Exception {
        Celular a = escanear(MESA_1);
        Celular b = escanear(MESA_1);
        Celular c = escanear(MESA_1);
        Celular deOtraCuenta = escanear(MESA_2);
        Celular otroLector = escanear(MESA_2);
        antiguedad(a, b, c);
        conectados(a, b, c, deOtraCuenta, otroLector);
        Mockito.clearInvocations(plantilla);

        salir(a).andExpect(status().isNoContent());

        List<Object[]> envios = cambiosDeAnfitrion();
        assertThat(envios).extracting(e -> (String) e[0])
                .containsExactlyInAnyOrder(a.token(), b.token(), c.token())
                .doesNotContain(deOtraCuenta.token(), otroLector.token());
        assertThat(envios).allSatisfy(e -> {
            assertThat(e[1]).isEqualTo("/queue/pedido");
            EventoTiempoReal evento = (EventoTiempoReal) e[2];
            assertThat(evento.tipo()).isEqualTo(TipoEvento.CAMBIO_DE_ANFITRION);
            assertThat(evento.cuentaId()).isEqualTo(a.cuentaId());
            assertThat(evento.pedidoId()).isNull();
        });
        // Ni a Caja ni a nadie más: solo a los celulares de la cuenta.
        assertThat(Mockito.mockingDetails(plantilla).getInvocations().stream()
                .filter(i -> i.getArguments().length > 0 && i.getArguments()[i.getArguments().length - 1]
                        instanceof EventoTiempoReal e && e.tipo() == TipoEvento.CAMBIO_DE_ANFITRION)
                .filter(i -> !i.getMethod().getName().equals("convertAndSendToUser"))).isEmpty();
    }

    // --- Ayudas

    private Celular escanear(String tokenQr) throws Exception {
        String respuesta = mvc.perform(post("/api/v1/public/mesas/" + tokenQr + "/sesiones").with(csrfReal(mvc)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String token = JsonPath.read(respuesta, "$.tokenSesion");
        Long cuentaId = jdbc.queryForObject("SELECT cuenta_id FROM cliente_sesion WHERE token_sesion = ?",
                Long.class, token);
        return new Celular(token, cuentaId);
    }

    /** La primera es la más vieja: se pisa creado_en para no depender de la velocidad del test. */
    private void antiguedad(Celular... masViejaPrimero) {
        Instant base = Instant.now().minusSeconds(600).truncatedTo(ChronoUnit.SECONDS);
        for (int i = 0; i < masViejaPrimero.length; i++) {
            jdbc.update("UPDATE cliente_sesion SET creado_en = ? WHERE token_sesion = ?",
                    Timestamp.from(base.plusSeconds(i * 60L)), masViejaPrimero[i].token());
        }
    }

    private void conectados(Celular... celulares) {
        Set<String> tokens = new java.util.HashSet<>();
        for (Celular c : celulares) {
            tokens.add(c.token());
        }
        when(conectadas.estaConectada(org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(inv -> tokens.contains(inv.<String>getArgument(0)));
    }

    private ResultActions salir(Celular celular) throws Exception {
        return mvc.perform(post(SALIR).with(csrfReal(mvc)).header("X-Session-Token", celular.token()));
    }

    private ResultActions enviarPedido(Celular celular, int cantidad) throws Exception {
        Long plato = jdbc.queryForObject("""
                SELECT p.id FROM plato p JOIN local l ON l.id = p.local_id
                WHERE p.nombre = 'Milanesa napolitana' AND l.nombre = 'La Esquina'""", Long.class);
        String cuerpo = "{\"uuidCliente\": \"%s\", \"items\": [{\"platoId\": %d, \"cantidad\": %d}]}"
                .formatted(UUID.randomUUID(), plato, cantidad);
        return mvc.perform(post("/api/v1/public/pedidos").with(csrfReal(mvc)).header("X-Session-Token", celular.token())
                .contentType("application/json").content(cuerpo));
    }

    private ResultActions cancelar(Celular celular, Long pedidoId) throws Exception {
        return mvc.perform(post("/api/v1/public/pedidos/" + pedidoId + "/cancelar").with(csrfReal(mvc))
                .header("X-Session-Token", celular.token()));
    }

    private Long pedidoDe(ResultActions respuesta) throws Exception {
        String cuerpo = respuesta.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return ((Number) JsonPath.read(cuerpo, "$.id")).longValue();
    }

    private String estado(Celular celular) throws Exception {
        return mvc.perform(get("/api/v1/public/sesion/estado").header("X-Session-Token", celular.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private boolean esAnfitrion(Celular celular) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT es_iniciador FROM cliente_sesion WHERE token_sesion = ?",
                Boolean.class, celular.token()));
    }

    private int anfitrionesDeLaCuenta(Celular celular) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM cliente_sesion WHERE cuenta_id = ? AND es_iniciador = TRUE",
                Integer.class, celular.cuentaId());
    }

    private String estadoDelPedido(Long pedidoId) {
        return jdbc.queryForObject("SELECT estado FROM pedido WHERE id = ?", String.class, pedidoId);
    }

    /** Los CAMBIO_DE_ANFITRION que salieron a la cola de algún celular: {token, destino, evento}. */
    private List<Object[]> cambiosDeAnfitrion() {
        return Mockito.mockingDetails(plantilla).getInvocations().stream()
                .filter(i -> i.getMethod().getName().equals("convertAndSendToUser") && i.getArguments().length == 3)
                .filter(i -> i.getArgument(2) instanceof EventoTiempoReal e
                        && e.tipo() == TipoEvento.CAMBIO_DE_ANFITRION)
                .map(i -> new Object[] { i.getArgument(0), i.getArgument(1), i.getArgument(2) })
                .toList();
    }
}
