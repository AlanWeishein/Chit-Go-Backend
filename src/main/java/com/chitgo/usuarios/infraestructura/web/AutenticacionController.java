package com.chitgo.usuarios.infraestructura.web;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.chitgo.usuarios.aplicacion.CerrarSesionService;
import com.chitgo.usuarios.aplicacion.ConsultarDispositivoService;
import com.chitgo.usuarios.aplicacion.ConsultarSesionService;
import com.chitgo.usuarios.aplicacion.ElegirCredencialService;
import com.chitgo.usuarios.aplicacion.HabilitarDispositivoService;
import com.chitgo.usuarios.aplicacion.IngresarConEmailService;
import com.chitgo.usuarios.aplicacion.IngresarConPinService;
import com.chitgo.usuarios.aplicacion.ResultadoDeHabilitacion;
import com.chitgo.usuarios.aplicacion.ResultadoDeIngreso;
import com.chitgo.usuarios.aplicacion.dto.CambioDeCredencialDto;
import com.chitgo.usuarios.aplicacion.dto.DispositivoDto;
import com.chitgo.usuarios.aplicacion.dto.IngresoConEmailDto;
import com.chitgo.usuarios.aplicacion.dto.IngresoConPinDto;
import com.chitgo.usuarios.aplicacion.dto.IngresoDeMozoDto;
import com.chitgo.usuarios.aplicacion.dto.SesionDto;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;
import com.chitgo.usuarios.infraestructura.seguridad.CookieDeDispositivo;
import com.chitgo.usuarios.infraestructura.seguridad.CookieDeSesion;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticación",
        description = "El login del personal (email, mozo, PIN), el primer ingreso, la sesión, el logout y el QR de staff.")
public class AutenticacionController {

    private final ConsultarSesionService consultarSesion;
    private final IngresarConPinService ingresarConPin;
    private final IngresarConEmailService ingresarConEmail;
    private final HabilitarDispositivoService habilitarDispositivo;
    private final ConsultarDispositivoService consultarDispositivo;
    private final ElegirCredencialService elegirCredencial;
    private final CerrarSesionService cerrarSesion;
    private final CookieDeSesion cookieDeSesion;
    private final CookieDeDispositivo cookieDeDispositivo;

    public AutenticacionController(ConsultarSesionService consultarSesion, IngresarConPinService ingresarConPin,
            IngresarConEmailService ingresarConEmail, HabilitarDispositivoService habilitarDispositivo,
            ConsultarDispositivoService consultarDispositivo, ElegirCredencialService elegirCredencial,
            CerrarSesionService cerrarSesion, CookieDeSesion cookieDeSesion, CookieDeDispositivo cookieDeDispositivo) {
        this.consultarSesion = consultarSesion;
        this.ingresarConPin = ingresarConPin;
        this.ingresarConEmail = ingresarConEmail;
        this.habilitarDispositivo = habilitarDispositivo;
        this.consultarDispositivo = consultarDispositivo;
        this.elegirCredencial = elegirCredencial;
        this.cerrarSesion = cerrarSesion;
        this.cookieDeSesion = cookieDeSesion;
        this.cookieDeDispositivo = cookieDeDispositivo;
    }

    /**
     * Responde 204 sin cuerpo y solo deja la cookie con el JWT: los datos se piden a GET /auth/sesion. El mozo,
     * además, necesita la de dispositivo.
     */
    @PostMapping("/pin")
    @Operation(summary = "Entra con el PIN",
            description = "Público. Mozo, Caja y Cocina, desde el QR de staff; el mozo además necesita la cookie de "
                    + "dispositivo de los últimos 7 días. Se bloquea a los 5 intentos fallidos.")
    @ApiResponse(responseCode = "204",
            description = "Entró. Sin cuerpo: la sesión queda en la cookie chitgo_sesion y los datos se piden a "
                    + "GET /auth/sesion.")
    public ResponseEntity<Void> pin(@Valid @RequestBody IngresoConPinDto pedido,
            @CookieValue(name = CookieDeDispositivo.NOMBRE, required = false) String habilitacion) {
        ResultadoDeIngreso resultado = ingresarConPin.ingresar(pedido.tokenStaff(), pedido.usuarioId(), pedido.pin(),
                habilitacion);
        return conCookie(resultado);
    }

    /**
     * Usuario y contraseña del mozo (P-32). Deja dos cookies: la de dispositivo, para que los próximos 7 días entre
     * con el PIN, y la de sesión, para que hoy entre sin el PIN (ST-37). Responde 204 sin cuerpo, como /auth/pin.
     */
    @PostMapping("/mozo/login")
    @Operation(summary = "Entra con el usuario y la contraseña del mozo",
            description = "Público (P-32). Habilita el dispositivo por 7 días para entrar con el PIN.")
    @ApiResponse(responseCode = "204",
            description = "Entró. Sin cuerpo: deja la cookie de dispositivo y la de sesión, y los datos se piden a "
                    + "GET /auth/sesion.")
    public ResponseEntity<Void> mozoLogin(@Valid @RequestBody IngresoDeMozoDto pedido) {
        ResultadoDeHabilitacion resultado = habilitarDispositivo.habilitar(pedido.tokenStaff(),
                pedido.nombreUsuario(), pedido.password());
        ResultadoDeIngreso ingreso = resultado.ingreso();
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookieDeDispositivo.crear(resultado.tokenDeDispositivo()).toString())
                .header(HttpHeaders.SET_COOKIE, cookieDeSesion.crear(ingreso.token(), ingreso.duracion()).toString())
                .build();
    }

    /**
     * Público: el front lo llama al abrir la app del mozo, porque no puede leer la cookie de dispositivo. 200 con
     * el mozo si hay una vigente; 204 si no, y entonces muestra P-32.
     */
    @GetMapping("/dispositivo")
    @Operation(summary = "Dice qué mozo habilitó este dispositivo",
            description = "Público. El front lo llama al abrir la app del mozo, porque no puede leer la cookie de "
                    + "dispositivo: 200 con el mozo si hay una vigente, 204 si no.")
    public ResponseEntity<DispositivoDto> dispositivo(
            @CookieValue(name = CookieDeDispositivo.NOMBRE, required = false) String habilitacion) {
        return consultarDispositivo.consultar(habilitacion)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** Admin y Gerente/Dueño (P-12). Como el de PIN: responde 204 sin cuerpo y solo deja la cookie. */
    @PostMapping("/admin/login")
    @Operation(summary = "Entra con email y contraseña",
            description = "Público. Para el Admin y el Gerente/Dueño (P-12).")
    @ApiResponse(responseCode = "204",
            description = "Entró. Sin cuerpo: la sesión queda en la cookie chitgo_sesion y los datos se piden a "
                    + "GET /auth/sesion.")
    public ResponseEntity<Void> adminLogin(@Valid @RequestBody IngresoConEmailDto pedido) {
        return conCookie(ingresarConEmail.ingresar(pedido.email(), pedido.password()));
    }

    /**
     * Primer ingreso o después de un blanqueo (P-29, P-30, P-31 y P-32b). Pide la sesión que abrió el login con
     * la credencial provisoria. Deja una cookie nueva, ya sin la marca, y responde 204 sin cuerpo.
     */
    @PostMapping("/credencial")
    @Operation(summary = "Guarda la credencial del primer ingreso o de después de un blanqueo",
            description = "Pide la sesión que abrió el login con la credencial provisoria (P-29, P-30, P-31 y P-32b). "
                    + "Mozo, Caja y Cocina eligen el PIN; el Admin y el Gerente/Dueño, la contraseña.")
    @ApiResponse(responseCode = "204",
            description = "Credencial guardada. Sin cuerpo: deja una cookie de sesión nueva y los datos se piden a "
                    + "GET /auth/sesion.")
    public ResponseEntity<Void> credencial(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @Valid @RequestBody CambioDeCredencialDto pedido) {
        return conCookie(elegirCredencial.elegir(usuario.usuarioId(), pedido.pin(), pedido.pinRepetido(),
                pedido.password(), pedido.passwordRepetida()));
    }

    /** No deja una cookie nueva: consultar la sesión no la renueva. */
    @GetMapping("/sesion")
    @Operation(summary = "Devuelve los datos de la sesión",
            description = "Los logins responden 204 y el front pide acá quién entró. No renueva la cookie y se puede "
                    + "usar con la credencial provisoria.")
    public SesionDto sesion(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return consultarSesion.consultar(usuario);
    }

    /**
     * Borra la cookie y mueve el "válido desde" del usuario, así un token copiado antes da 401 (CP-13-01). Cierra
     * la sesión en todos sus dispositivos. Con un token que ya no vale, la seguridad responde 401 antes de llegar.
     */
    @PostMapping("/logout")
    @Operation(summary = "Cierra la sesión en todos los dispositivos",
            description = "Borra la cookie, y un token copiado antes da 401 (CP-13-01).")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        cerrarSesion.cerrar(usuario.usuarioId());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookieDeSesion.borrar().toString())
                .build();
    }

    private ResponseEntity<Void> conCookie(ResultadoDeIngreso resultado) {
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookieDeSesion.crear(resultado.token(), resultado.duracion()).toString())
                .build();
    }
}
