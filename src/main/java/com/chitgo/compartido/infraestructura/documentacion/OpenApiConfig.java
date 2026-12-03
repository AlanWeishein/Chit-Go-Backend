package com.chitgo.compartido.infraestructura.documentacion;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * El título y la descripción de Swagger (ST-44). Swagger se prende solo en dev y demo, desde los yml; fuera de esos
 * perfiles este bean queda sin usar.
 *
 * <p>No declara ningún esquema de seguridad: la cookie de sesión es HttpOnly y el botón "Authorize" de Swagger no la
 * puede cargar. Se entra con el login desde el mismo Swagger y la cookie queda en el navegador.
 */
@Configuration
public class OpenApiConfig {

    static final String TITULO = "Chit&Go API";

    private static final String DESCRIPCION = """
            Para probar desde acá:

            1. `GET /api/v1/ping`. Cualquier respuesta deja la cookie `XSRF-TOKEN`, y el "Try it out" la manda sola \
            en el header `X-XSRF-TOKEN` en los POST, PUT, PATCH y DELETE.
            2. Entrar con `POST /api/v1/auth/admin/login` (Admin o Gerente/Dueño, con email y contraseña), o con \
            `POST /api/v1/auth/mozo/login` y `POST /api/v1/auth/pin` (Mozo, Caja y Cocina). La cookie de sesión queda \
            en el navegador y viaja sola: no hace falta el botón "Authorize".
            3. Con eso, el "Try it out" del resto. Los permisos son los del rol que entró: lo de otro rol da 403.
            4. El WebSocket (`/ws`, STOMP) no está en Swagger.
            """;

    @Bean
    OpenAPI documentacionDeLaApi() {
        return new OpenAPI().info(new Info().title(TITULO).version("MVP 1").description(DESCRIPCION));
    }
}
