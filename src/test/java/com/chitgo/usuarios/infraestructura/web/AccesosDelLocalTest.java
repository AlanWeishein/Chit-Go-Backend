package com.chitgo.usuarios.infraestructura.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import com.chitgo.usuarios.dominio.UsuarioAutenticado;

/**
 * RF-13 y HU-16 (ST-43): el Admin y el Gerente/Dueño ven el token de staff de su local, y nadie más. La respuesta trae
 * solo el local y el token: ni el de la pantalla ni el propietario. Contra el MySQL del Compose y la seed, con los
 * permisos de cada rol sacados de {@code rol_permiso}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
class AccesosDelLocalTest {

    private static final String ADMIN = "/api/v1/admin/local/accesos";
    private static final String GERENTE = "/api/v1/gerente/local/accesos";
    private static final String TOKEN_LA_ESQUINA = "83f39b25-deac-4fde-80cc-4cfdf8117713";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    private Long local(String nombre) {
        return jdbc.queryForObject("SELECT id FROM local WHERE nombre = ?", Long.class, nombre);
    }

    private List<SimpleGrantedAuthority> permisos(String rol) {
        return jdbc.queryForList("SELECT p.codigo FROM permiso p JOIN rol_permiso rp ON rp.permiso_id = p.id "
                + "JOIN rol r ON r.id = rp.rol_id WHERE r.codigo = ?", String.class, rol)
                .stream().map(SimpleGrantedAuthority::new).toList();
    }

    private RequestPostProcessor personal(String rol) {
        Long local = local("La Esquina");
        Long id = jdbc.queryForObject("SELECT u.id FROM usuario u JOIN rol r ON r.id = u.rol_id "
                + "WHERE u.local_id = ? AND r.codigo = ? ORDER BY u.id LIMIT 1", Long.class, local, rol);
        return sesion(id, rol, local);
    }

    private RequestPostProcessor gerente(String email) {
        Long id = jdbc.queryForObject("SELECT id FROM usuario WHERE email = ?", Long.class, email);
        return sesion(id, "GERENTE_DUENO", null);
    }

    private RequestPostProcessor sesion(Long id, String rol, Long local) {
        return authentication(new UsernamePasswordAuthenticationToken(
                new UsuarioAutenticado(id, rol, local, false, Instant.now().plusSeconds(600)), null, permisos(rol)));
    }

    private void soloLocalYToken(String ruta, RequestPostProcessor quien, String local) throws Exception {
        String token = jdbc.queryForObject("SELECT token_staff FROM local WHERE nombre = ?", String.class, local);
        String respuesta = mvc.perform(get(ruta).with(quien)).andExpect(status().isOk())
                .andExpect(jsonPath("$.localId").value(local(local)))
                .andExpect(jsonPath("$.tokenStaff").value(token))
                .andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(respuesta).propertyNames()).containsExactlyInAnyOrder("localId", "tokenStaff");
    }

    @Test
    void elAdminVeElTokenDeStaffDeSuLocalYNadaMas() throws Exception {
        soloLocalYToken(ADMIN, personal("ADMIN"), "La Esquina");
        mvc.perform(get(ADMIN).with(personal("ADMIN"))).andExpect(jsonPath("$.tokenStaff").value(TOKEN_LA_ESQUINA));
    }

    @Test
    void cadaGerenteVeElDeSuLocal() throws Exception {
        soloLocalYToken(GERENTE, gerente("dueno@laesquina.test"), "La Esquina");
        mvc.perform(get(GERENTE).with(gerente("dueno@laesquina.test")))
                .andExpect(jsonPath("$.tokenStaff").value(TOKEN_LA_ESQUINA));
        soloLocalYToken(GERENTE, gerente("dueno@elpuerto.test"), "El Puerto");
    }

    @Test
    void cadaUnoEnLaRutaDelOtroDa403() throws Exception {
        mvc.perform(get(GERENTE).with(personal("ADMIN"))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Esta acción es del Gerente/Dueño"));
        mvc.perform(get(ADMIN).with(gerente("dueno@laesquina.test"))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Esta acción es de un local"));
    }

    @Test
    void cajaMozoYCocinaNoLoVenYSinSesionDa401() throws Exception {
        for (String rol : List.of("CAJA", "MOZO", "COCINA")) {
            for (String ruta : List.of(ADMIN, GERENTE)) {
                mvc.perform(get(ruta).with(personal(rol))).andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.detail").value("No tenés permiso para hacer esto."));
            }
        }
        mvc.perform(get(ADMIN)).andExpect(status().isUnauthorized());
        mvc.perform(get(GERENTE)).andExpect(status().isUnauthorized());
    }
}
