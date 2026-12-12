package com.chitgo.usuarios.aplicacion;

import java.time.Duration;

import org.springframework.stereotype.Component;

import com.chitgo.compartido.aplicacion.ReglasDelNegocio;
import com.chitgo.usuarios.dominio.DatosDeSesion;
import com.chitgo.usuarios.dominio.Local;
import com.chitgo.usuarios.dominio.Usuario;
import com.chitgo.usuarios.dominio.puertos.EmisorDeTokens;

/**
 * Lo que hacen todos los logins cuando la credencial ya está verificada, y la renovación de cada request:
 * emitir el token con el T de RNF-14. Los datos de la sesión los arma ConsultarSesionService para GET /auth/sesion.
 */
@Component
class AperturaDeSesion {

    private final EmisorDeTokens emisor;
    private final ReglasDelNegocio reglas;

    AperturaDeSesion(EmisorDeTokens emisor, ReglasDelNegocio reglas) {
        this.emisor = emisor;
        this.reglas = reglas;
    }

    /** @param local NULL para el Gerente/Dueño */
    ResultadoDeIngreso abrir(Usuario usuario, Local local) {
        Duration duracion = duracionPara(usuario, local, reglas);
        Long localId = local != null ? local.getId() : null;
        DatosDeSesion datos = new DatosDeSesion(usuario.getId(), usuario.getRol().getCodigo(), localId,
                usuario.isDebeCambiarCredencial());
        return new ResultadoDeIngreso(emisor.emitir(datos, duracion), duracion);
    }

    /**
     * El T según el rol. Caja, {@code sesion-de-caja} (una hora por defecto, 09/10), que no la configura el Admin.
     * El resto, el del local (10 por defecto, en la base). El Gerente/Dueño no tiene local, y por lo tanto no
     * tiene el T que configura el Admin: {@code sesion-sin-local} (10 minutos por defecto).
     */
    static Duration duracionPara(Usuario usuario, Local local, ReglasDelNegocio reglas) {
        if (usuario.getRol().esCaja()) {
            return reglas.sesionDeCaja();
        }
        return local != null ? Duration.ofMinutes(local.getMinutosInactividadSesion()) : reglas.sesionSinLocal();
    }
}
