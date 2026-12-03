package com.chitgo.usuarios.aplicacion;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.chitgo.compartido.dominio.AccesoDenegadoException;
import com.chitgo.compartido.dominio.NoEncontradoException;
import com.chitgo.usuarios.dominio.Local;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;
import com.chitgo.usuarios.dominio.puertos.LocalRepository;

/**
 * RF-13 (ST-43): el token de staff del local, para que el Admin y el Gerente/Dueño vean el QR de staff y el link de
 * caja desde la sección Accesos. Solo lectura: regenerarlo queda para el MVP 2. Las direcciones las arma el front con
 * su origen, como el QR de las mesas, así que la respuesta trae nada más que el local y el token.
 */
@Service
@Transactional(readOnly = true)
public class AccesosDelLocalService {

    private final LocalRepository locales;
    private final LocalDelGerenteService localDelGerente;

    public AccesosDelLocalService(LocalRepository locales, LocalDelGerenteService localDelGerente) {
        this.locales = locales;
        this.localDelGerente = localDelGerente;
    }

    /** El local de la sesión, como {@code PantallaService.acceso}. */
    public AccesosDelLocal delAdmin(UsuarioAutenticado usuario) {
        if (usuario.localId() == null) throw new AccesoDenegadoException("Esta acción es de un local");
        return dto(usuario.localId());
    }

    /** El local del que es propietario. El Admin recibe 403 "Esta acción es del Gerente/Dueño". */
    public AccesosDelLocal delGerente(UsuarioAutenticado usuario) {
        return dto(localDelGerente.resolver(usuario, null));
    }

    private AccesosDelLocal dto(Long localId) {
        Local local = locales.buscarPorId(localId).orElseThrow(() -> new NoEncontradoException("El local no existe"));
        return new AccesosDelLocal(local.getId(), local.getTokenStaff());
    }

    public record AccesosDelLocal(Long localId, String tokenStaff) { }
}
