package com.chitgo.compartido.infraestructura.seguridad;

import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.chitgo.usuarios.aplicacion.RenovarSesionService;
import com.chitgo.usuarios.infraestructura.seguridad.AutenticadorPorToken;
import com.chitgo.usuarios.infraestructura.seguridad.ControlDeCredencialProvisoria;
import com.chitgo.usuarios.infraestructura.seguridad.CookieDeSesion;
import com.chitgo.usuarios.infraestructura.seguridad.FiltroDeSesion;

/**
 * Sesión sin estado: el JWT viaja en la cookie HttpOnly y FiltroDeSesion lo valida en cada request. Casi
 * todas las rutas con sesión lo renuevan, así que a los T minutos sin actividad vence solo (RNF-14).
 *
 * <p>CSRF con el token de Spring para SPA ({@code csrf.spa()}): el back deja la cookie XSRF-TOKEN, legible
 * desde JavaScript, y el front la devuelve en el header X-XSRF-TOKEN en cada POST, PUT, PATCH y DELETE,
 * también en los logins. Sin ese header responde 403.
 *
 * <p>Con la credencial provisoria (primer ingreso o blanqueo) solo se puede elegir la propia, consultar la
 * sesión y cerrarla: el resto da 403 con el código CREDENCIAL_PROVISORIA.
 */
@Configuration
@EnableMethodSecurity // Prende los PreAuthorize de los controllers
public class SecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, CookieDeSesion cookieDeSesion, // saber leer y escribir la cookie del JWT
            AutenticadorPorToken autenticador, RenovarSesionService renovacion, //valida el JWT y arma el usuario el autenticador, el Renovar sesion service renueva el token en cada request
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errores) throws Exception {

        ControlDeCredencialProvisoria credencialPropia = new ControlDeCredencialProvisoria(); // cre el control de credecial provisoria: el user que entra por primera vez o que le bloquearon la clave

        // El mismo repositorio que arma spa(), con SameSite=Strict y el Secure de la cookie de sesión.
        CookieCsrfTokenRepository tokensCsrf = CookieCsrfTokenRepository.withHttpOnlyFalse(); // crea un repositorio de toquens CSRF en una cookie que JS si puede leer asi el front copia el header X-XSRF-TOKEN
        tokensCsrf.setCookieCustomizer(cookie -> cookie.sameSite("Strict").secure(cookieDeSesion.esSegura())); // el navegador no manda request que vienen de otro sitio y secure si la cookie de sesion los es (solo viaja por HTTPS)

        RequestMatcher publicas = new OrRequestMatcher( // rutas publicas
                pathPattern("/api/v1/ping"), pathPattern("/api/v1/public/**"),
                pathPattern(HttpMethod.GET, "/api/v1/pantalla/*/pedidos-en-curso"),
                // El handshake es publico; STOMP autentica el CONNECT.
                pathPattern("/ws/**"),
                pathPattern(HttpMethod.POST, "/api/v1/auth/pin"),
                pathPattern(HttpMethod.POST, "/api/v1/auth/mozo/login"),
                pathPattern(HttpMethod.POST, "/api/v1/auth/admin/login"),
                pathPattern(HttpMethod.GET, "/api/v1/auth/dispositivo"),
                // Swagger (ST-44): la página, sus archivos y el JSON. Solo responden en dev y demo; si no, 404.
                pathPattern("/api/swagger-ui.html"), pathPattern("/api/swagger-ui/**"),
                pathPattern("/api/docs/**"), pathPattern("/api/docs.yaml"),
                pathPattern("/error"));
        // No renuevan el token: las públicas, que no piden sesión (los logins dejan la suya); /auth/sesion,
        // porque consultarla no cuenta como actividad; /auth/credencial, que deja su cookie nueva, y
        // /auth/logout, que la borra.
        RequestMatcher noRenuevan = new OrRequestMatcher(publicas,  // las rutas que no renuevan token
                pathPattern(HttpMethod.GET, "/api/v1/auth/sesion"),
                pathPattern(HttpMethod.POST, "/api/v1/auth/credencial"),
                pathPattern(HttpMethod.POST, "/api/v1/auth/logout"));

        http.sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS)) // Spring no crea nu usa sesiones del servidor.Toda la idenditad viene del JWT
            .csrf(csrf -> csrf.spa().csrfTokenRepository(tokensCsrf))
            .formLogin(AbstractHttpConfigurer::disable) // apaga  tres cosas que Spring trae por defecto
            .httpBasic(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .addFilterBefore(new FiltroDeSesion(cookieDeSesion, autenticador, renovacion, noRenuevan), // mete FiltroDeSesion antes del filtro de login de Spring. Asi, cuando Sprig pregunte quien es, el usuario ya esta cargado desde la cookie
                    UsernamePasswordAuthenticationFilter.class)
            // Los 401 y 403 salen como ProblemDetail desde ManejadorDeErrores.
            .exceptionHandling(excepciones -> excepciones
                .authenticationEntryPoint((request, response, e) -> errores.resolveException(request, response, null, e))
                .accessDeniedHandler((request, response, e) ->
                        errores.resolveException(request, response, null, credencialPropia.traducir(e))))
            .authorizeHttpRequests(rutas -> rutas // las reglas de acceso, en orden; gana la primera que coincide:
                .requestMatchers(publicas).permitAll() // las publicas pasan sin sesion
                // Las únicas que se pueden usar con la credencial provisoria.
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/credencial", "/api/v1/auth/logout").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/sesion").authenticated()
                .anyRequest().access(credencialPropia));
        return http.build(); // arma la cadena
    }
}
