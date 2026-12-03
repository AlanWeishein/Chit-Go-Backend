package com.chitgo.usuarios.infraestructura.web;

import static com.chitgo.pruebas.CsrfReal.csrfReal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.chitgo.usuarios.dominio.UsuarioAutenticado;

/**
 * CU-30 (RNF-14, ST-43): el Admin ve y cambia el T de inactividad del local, de 5 a 60 minutos, y el cambio queda en
 * la auditoría. Contra el MySQL del Compose y la seed, con rollback. Los permisos de cada rol salen de
 * {@code rol_permiso}, como en FlujoSprint3Test, así el test también mira la matriz de la base.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
class TiempoDeInactividadTest {

    private static final String RUTA = "/api/v1/admin/local/config";
    private static final String FUERA_DE_RANGO =
            "El tiempo de inactividad tiene que ser un número entero de 5 a 60 minutos";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    private Long local(String nombre) {
        return jdbc.queryForObject("SELECT id FROM local WHERE nombre = ?", Long.class, nombre);
    }

    private int minutos(String nombre) {
        return jdbc.queryForObject("SELECT minutos_inactividad_sesion FROM local WHERE nombre = ?", Integer.class,
                nombre);
    }

    private int registros() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM registro_auditoria WHERE accion = 'CAMBIAR_INACTIVIDAD'",
                Integer.class);
    }

    private List<SimpleGrantedAuthority> permisos(String rol) {
        return jdbc.queryForList("SELECT p.codigo FROM permiso p JOIN rol_permiso rp ON rp.permiso_id = p.id "
                + "JOIN rol r ON r.id = rp.rol_id WHERE r.codigo = ?", String.class, rol)
                .stream().map(SimpleGrantedAuthority::new).toList();
    }

    /** Un empleado de La Esquina con los permisos de su rol. */
    private RequestPostProcessor personal(String rol) {
        Long local = local("La Esquina");
        Long id = jdbc.queryForObject("SELECT u.id FROM usuario u JOIN rol r ON r.id = u.rol_id "
                + "WHERE u.local_id = ? AND r.codigo = ? ORDER BY u.id LIMIT 1", Long.class, local, rol);
        return sesion(id, rol, local, permisos(rol));
    }

    private RequestPostProcessor admin() {
        return personal("ADMIN");
    }

    private RequestPostProcessor gerente() {
        Long id = jdbc.queryForObject("SELECT id FROM usuario WHERE email = 'dueno@laesquina.test'", Long.class);
        return sesion(id, "GERENTE_DUENO", null, permisos("GERENTE_DUENO"));
    }

    private static RequestPostProcessor sesion(Long id, String rol, Long local, List<SimpleGrantedAuthority> permisos) {
        return authentication(new UsernamePasswordAuthenticationToken(
                new UsuarioAutenticado(id, rol, local, false, Instant.now().plusSeconds(600)), null, permisos));
    }

    private ResultActions cambiar(RequestPostProcessor quien, String cuerpo) throws Exception {
        return mvc.perform(put(RUTA).with(quien).with(csrfReal(mvc)).contentType("application/json").content(cuerpo));
    }

    @Test
    void elAdminCambiaElTDeSuLocalYQuedaAuditado() throws Exception {
        int antes = registros();
        mvc.perform(get(RUTA).with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.minutosInactividadSesion").value(10));

        cambiar(admin(), "{\"minutosInactividadSesion\":15}").andExpect(status().isOk())
                .andExpect(jsonPath("$.minutosInactividadSesion").value(15));

        mvc.perform(get(RUTA).with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.minutosInactividadSesion").value(15));
        assertThat(minutos("El Puerto")).isEqualTo(10);
        assertThat(registros()).isEqualTo(antes + 1);
        var fila = jdbc.queryForMap("""
                SELECT local_id, usuario_id, entidad, entidad_id,
                       JSON_EXTRACT(valor_anterior, '$.minutosInactividadSesion') AS anterior,
                       JSON_EXTRACT(valor_nuevo, '$.minutosInactividadSesion') AS nuevo
                FROM registro_auditoria WHERE accion = 'CAMBIAR_INACTIVIDAD' ORDER BY id DESC LIMIT 1""");
        Long esquina = local("La Esquina");
        Long adminId = jdbc.queryForObject("SELECT id FROM usuario WHERE email = 'admin@laesquina.test'", Long.class);
        assertThat(((Number) fila.get("local_id")).longValue()).isEqualTo(esquina);
        assertThat(((Number) fila.get("usuario_id")).longValue()).isEqualTo(adminId);
        assertThat(fila.get("entidad")).isEqualTo("LOCAL");
        assertThat(((Number) fila.get("entidad_id")).longValue()).isEqualTo(esquina);
        assertThat(fila.get("anterior").toString()).isEqualTo("10");
        assertThat(fila.get("nuevo").toString()).isEqualTo("15");
    }

    @Test
    void losBordesCincoYSesentaSeAceptan() throws Exception {
        for (int valor : List.of(5, 60)) {
            cambiar(admin(), "{\"minutosInactividadSesion\":" + valor + "}").andExpect(status().isOk())
                    .andExpect(jsonPath("$.minutosInactividadSesion").value(valor));
            assertThat(minutos("La Esquina")).isEqualTo(valor);
        }
    }

    @Test
    void fueraDelRangoNullSinElCampoODecimalDa400YNoCambiaNada() throws Exception {
        int antes = registros();
        for (String cuerpo : List.of("{\"minutosInactividadSesion\":4}", "{\"minutosInactividadSesion\":61}",
                "{\"minutosInactividadSesion\":0}", "{\"minutosInactividadSesion\":-1}",
                "{\"minutosInactividadSesion\":null}", "{}", "{\"minutosInactividadSesion\":10.5}",
                "{\"minutosInactividadSesion\":99999999999}")) {
            cambiar(admin(), cuerpo).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(FUERA_DE_RANGO));
            assertThat(minutos("La Esquina")).as(cuerpo).isEqualTo(10);
        }
        assertThat(registros()).isEqualTo(antes);
    }

    @Test
    void elMismoValorResponde200SinRegistroNuevo() throws Exception {
        int antes = registros();

        cambiar(admin(), "{\"minutosInactividadSesion\":10}").andExpect(status().isOk())
                .andExpect(jsonPath("$.minutosInactividadSesion").value(10));

        assertThat(registros()).isEqualTo(antes);
    }

    @Test
    void soloElAdminConSesionYCsrf() throws Exception {
        for (RequestPostProcessor otro : List.of(personal("CAJA"), personal("MOZO"), personal("COCINA"), gerente())) {
            mvc.perform(get(RUTA).with(otro)).andExpect(status().isForbidden());
            cambiar(otro, "{\"minutosInactividadSesion\":15}").andExpect(status().isForbidden());
        }
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        cambiar(request -> request, "{\"minutosInactividadSesion\":15}").andExpect(status().isUnauthorized());
        mvc.perform(put(RUTA).with(admin()).contentType("application/json")
                .content("{\"minutosInactividadSesion\":15}")).andExpect(status().isForbidden());
        assertThat(minutos("La Esquina")).isEqualTo(10);
    }

    @Test
    void conElPermisoPeroSinLocalDa403DeUnLocal() throws Exception {
        // Hoy nadie sin local tiene local.configurar; si el Gerente/Dueño lo recibe algún día, el service lo frena.
        Long id = jdbc.queryForObject("SELECT id FROM usuario WHERE email = 'dueno@laesquina.test'", Long.class);
        var sinLocal = sesion(id, "GERENTE_DUENO", null, List.of(new SimpleGrantedAuthority("local.configurar")));

        mvc.perform(get(RUTA).with(sinLocal)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Esta acción es de un local"));
        cambiar(sinLocal, "{\"minutosInactividadSesion\":15}").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Esta acción es de un local"));
    }
}
