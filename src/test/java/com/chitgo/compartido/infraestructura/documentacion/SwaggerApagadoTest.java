package com.chitgo.compartido.infraestructura.documentacion;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Swagger sin perfil (ST-44): está apagado en application.yml. Las rutas siguen siendo públicas en SecurityConfig,
 * pero nadie las atiende y dan 404, no 401.
 *
 * <p>Es el único test que arranca sin dev. Sin Flyway: con las ubicaciones de application.yml no encuentra la
 * R__datos_de_prueba que ya está aplicada en la base y no deja arrancar. Acá solo se miran rutas.
 */
@SpringBootTest(properties = "spring.flyway.enabled=false")
@AutoConfigureMockMvc
class SwaggerApagadoTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void sinPerfilNiElJsonNiLaPaginaResponden() throws Exception {
        for (String ruta : new String[] {"/api/docs", "/api/docs.yaml", "/api/docs/swagger-config",
                "/api/swagger-ui.html", "/api/swagger-ui/index.html"}) {
            mvc.perform(get(ruta)).andExpect(status().isNotFound());
        }
    }
}
