package com.chitgo.usuarios.aplicacion;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.chitgo.compartido.aplicacion.ReglasDelNegocio;
import com.chitgo.compartido.dominio.NoEncontradoException;
import com.chitgo.compartido.dominio.Reloj;
import com.chitgo.usuarios.dominio.Local;
import com.chitgo.usuarios.dominio.Usuario;
import com.chitgo.usuarios.dominio.UsuarioBloqueadoException;
import com.chitgo.usuarios.dominio.UsuarioOContrasenaIncorrectosException;
import com.chitgo.usuarios.dominio.puertos.CodificadorDeClaves;
import com.chitgo.usuarios.dominio.puertos.EmisorDeHabilitaciones;
import com.chitgo.usuarios.dominio.puertos.LocalRepository;
import com.chitgo.usuarios.dominio.puertos.UsuarioRepository;

/**
 * Usuario y contraseña del mozo, la primera vez y cada 7 días (RF-13, P-32). Habilita el dispositivo, para que
 * los próximos días entre con el PIN, y abre la sesión: el día que pone la contraseña no le pide el PIN (ST-37).
 * Los fallos suman intentos y bloquean a los 5 (RNF-07), con el mismo contador que el PIN.
 */
@Service
public class HabilitarDispositivoService {

    private final LocalRepository locales;
    private final UsuarioRepository usuarios;
    private final CodificadorDeClaves codificador;
    private final EmisorDeHabilitaciones emisor;
    private final AperturaDeSesion apertura;
    private final Reloj reloj;
    private final ReglasDelNegocio reglas;

    /** Como en el login con email: para que un usuario que no existe tarde lo mismo que uno que sí. */
    private final String hashDeRelleno;

    HabilitarDispositivoService(LocalRepository locales, UsuarioRepository usuarios, CodificadorDeClaves codificador,
            EmisorDeHabilitaciones emisor, AperturaDeSesion apertura, Reloj reloj, ReglasDelNegocio reglas) {
        this.locales = locales;
        this.usuarios = usuarios;
        this.codificador = codificador;
        this.emisor = emisor;
        this.apertura = apertura;
        this.reloj = reloj;
        this.reglas = reglas;
        this.hashDeRelleno = codificador.hashear(UUID.randomUUID().toString());
    }

    /**
     * El intento fallido se guarda aunque la respuesta sea un error: por eso esa excepción no deshace la
     * transacción.
     *
     * @throws NoEncontradoException                  si el token de staff no es de ningún local
     * @throws UsuarioOContrasenaIncorrectosException si el usuario no es un mozo activo de ese local, si tiene una
     *                                                ausencia que cubre hoy, o si la contraseña no coincide, esté
     *                                                bloqueado o no
     * @throws UsuarioBloqueadoException              si está bloqueado y la contraseña es la correcta (CP-10-12):
     *                                                no deja ninguna de las dos cookies
     */
    @Transactional(noRollbackFor = UsuarioOContrasenaIncorrectosException.class)
    public ResultadoDeHabilitacion habilitar(String tokenStaff, String nombreUsuario, String password) {
        Local local = locales.buscarPorTokenStaff(tokenStaff)
                .orElseThrow(() -> new NoEncontradoException(ConsultarStaffService.QR_INVALIDO)); //Busca el local por Token Staff, si no existe 404
        // El nombre de usuario es único dentro del local del QR. Un dado de baja, alguien de otro rol o un mozo con
        // una ausencia vigente (decidido el 20/10, punto 11) da lo mismo que uno que no existe, y no suma intentos.
        Usuario usuario = usuarios.buscarPorNombreDeUsuarioParaIngreso(local.getId(), nombreUsuario.strip())
                .filter(Usuario::isActivo)
                .filter(u -> u.getRol().esMozo())
                .filter(u -> !usuarios.tieneAusenciaVigente(u.getId(), local.getId(), DiaDelLocal.hoy(reloj, reglas)))
                .orElse(null); // Busca el mozo por el nombre de usuario dentro de ese local y filtra: activo,rol mozo y sin ausencia hoy. Si algo falla, queda null
        if (usuario == null) {
            codificador.verificar(password, hashDeRelleno);
            throw new UsuarioOContrasenaIncorrectosException(); //Tira el mismo error que si fuera una contraseña mala: no se puede saber si el usuario existe
        }

        // La contraseña se verifica siempre, también bloqueado, así los tres casos tardan lo mismo (CP-11-04).
        boolean coincide = codificador.verificar(password, usuario.getHashPassword()); // verifica la contraseña contra el hash siempre, aunque este bloqueado
        if (usuario.estaBloqueado(reloj.ahora())) {
            // 423 solo a quien prueba que sabe la contraseña (B', decidido el 20/10, punto 4): el resto no se
            // entera de que el usuario existe y está bloqueado. Ninguno de los dos suma intentos.
            if (coincide) {
                throw new UsuarioBloqueadoException();
            }
            throw new UsuarioOContrasenaIncorrectosException();
        } // Si esta bloqueado, el 423 lo recibe quien puso la contraseña correcta sino tira  la misma exepcion de UsuarioContraseñaIncorrectos
        if (!coincide) {
            usuario.registrarIntentoFallido(reglas.intentosParaBloquear());
            throw new UsuarioOContrasenaIncorrectosException();
        }// contraseña mala suma un intento
        usuario.registrarIngreso();
        return new ResultadoDeHabilitacion(emisor.emitir(usuario.getId()), apertura.abrir(usuario, local)); // resetea los intentos y devulve 2 cosas: el token de dispositivo
        // (emisor.emitir) y la sesion (apertura.abrir)
    }
}
