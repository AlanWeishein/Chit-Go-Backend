package com.chitgo.compartido.infraestructura.documentacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Swagger con el perfil dev (ST-44): la página, sus archivos, el swagger-config y el JSON responden sin sesión, en
 * las rutas de adentro de /api. Las de antes ya no son públicas. Solo lee: no toca la base.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class SwaggerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void elJsonRespondeSinSesionConElTituloYLosEndpoints() throws Exception {
        mvc.perform(get("/api/docs"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.openapi").exists())
                .andExpect(jsonPath("$.info.title").value(OpenApiConfig.TITULO))
                .andExpect(jsonPath("$.info.version").value("MVP 1"))
                .andExpect(jsonPath("$.paths['/api/v1/ping']").exists())
                // Sin esquema de seguridad: la sesión es una cookie HttpOnly que Swagger no puede cargar.
                .andExpect(jsonPath("$.components.securitySchemes").doesNotExist())
                .andExpect(jsonPath("$.security").doesNotExist());
    }

    @Test
    void elJsonTraeLosTagsEnEspanolYNoElSuperadmin() throws Exception {
        mvc.perform(get("/api/docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/ping'].get.tags[0]").value("Ping"))
                .andExpect(jsonPath("$.paths['/api/v1/caja/cuentas'].get.tags[0]").value("Caja"))
                .andExpect(jsonPath("$.tags[?(@.name == 'Gerente/Dueño')].description").isNotEmpty())
                // Sin @Tag, springdoc inventa uno con el nombre de la clase.
                .andExpect(jsonPath("$.tags[?(@.name =~ /.*-controller/)]").isEmpty())
                .andExpect(jsonPath("$.paths['/api/v1/superadmin/locales']").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/superadmin/gerentes/desbloquear']").doesNotExist());
    }

    @Test
    void losLoginsDocumentanEl204SinCuerpoYNoUn200() throws Exception {
        // ST-46: el profe miró la respuesta del login en Swagger. Ahora es un 204 que solo deja la cookie.
        for (String login : new String[] {"pin", "mozo/login", "admin/login", "credencial"}) {
            String respuestas = "$.paths['/api/v1/auth/" + login + "'].post.responses";
            mvc.perform(get("/api/docs"))
                    .andExpect(jsonPath(respuestas + "['204'].description").value(containsString("GET /auth/sesion")))
                    .andExpect(jsonPath(respuestas + "['204'].content").doesNotExist())
                    .andExpect(jsonPath(respuestas + "['200']").doesNotExist());
        }
    }

    @Test
    void laPaginaRedirigeAlIndexYCargaSusArchivosSinSesion() throws Exception {
        String destino = mvc.perform(get("/api/swagger-ui.html"))
                .andExpect(status().isFound())
                .andReturn().getResponse().getHeader(HttpHeaders.LOCATION);
        assertThat(destino).endsWith("/api/swagger-ui/index.html");

        mvc.perform(get("/api/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML));
        // El index pide estos con rutas relativas, así que cuelgan de /api/swagger-ui/.
        for (String archivo : new String[] {"swagger-ui-bundle.js", "swagger-ui.css", "swagger-initializer.js"}) {
            mvc.perform(get("/api/swagger-ui/" + archivo)).andExpect(status().isOk());
        }
    }

    @Test
    void elInitializerPideElSwaggerConfigYMandaElCsrf() throws Exception {
        String initializer = mvc.perform(get("/api/swagger-ui/swagger-initializer.js"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(initializer).contains("\"configUrl\" : \"/api/docs/swagger-config\"")
                .contains("XSRF-TOKEN").contains("X-XSRF-TOKEN");

        mvc.perform(get("/api/docs/swagger-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("/api/docs"))
                .andExpect(jsonPath("$.docExpansion").value("none"))
                .andExpect(jsonPath("$.tagsSorter").value("alpha"));
    }

    @Test
    void lasRutasDeAntesYaNoSonPublicas() throws Exception {
        for (String ruta : new String[] {"/swagger-ui.html", "/swagger-ui/index.html", "/v3/api-docs",
                "/v3/api-docs/swagger-config"}) {
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        }
    }
}
