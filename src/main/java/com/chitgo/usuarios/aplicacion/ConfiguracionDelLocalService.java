package com.chitgo.usuarios.aplicacion;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.chitgo.auditoria.dominio.puertos.Auditor;
import com.chitgo.compartido.dominio.AccesoDenegadoException;
import com.chitgo.compartido.dominio.NoEncontradoException;
import com.chitgo.compartido.dominio.SolicitudInvalidaException;
import com.chitgo.usuarios.dominio.Local;
import com.chitgo.usuarios.dominio.UsuarioAutenticado;
import com.chitgo.usuarios.dominio.puertos.LocalRepository;

/**
 * CU-30 (RNF-14, P-34): el T de inactividad del local, que ve y cambia el Admin. El rango lo controla {@link Local};
 * acá solo se mira que llegue un entero. El cambio vale desde el próximo request de cada sesión, porque la renovación
 * lee el local de la base (ST-43).
 */
@Service
public class ConfiguracionDelLocalService {

    static final String ACCION = "CAMBIAR_INACTIVIDAD";
    static final String ENTIDAD = "LOCAL";

    private final LocalRepository locales;
    private final Auditor auditor;

    public ConfiguracionDelLocalService(LocalRepository locales, Auditor auditor) {
        this.locales = locales;
        this.auditor = auditor;
    }

    @Transactional(readOnly = true)
    public ConfiguracionDelLocal consultar(UsuarioAutenticado usuario) {
        return dto(localDe(usuario));
    }

    /**
     * Si el valor es el mismo que ya tenía, no guarda ni audita.
     *
     * @param minutos llega como BigDecimal porque Jackson pasaría un 10.5 a 10 sin avisar si el campo fuera entero
     */
    @Transactional
    public ConfiguracionDelLocal cambiar(UsuarioAutenticado usuario, BigDecimal minutos) {
        int nuevos = entero(minutos);
        Local local = localDe(usuario);
        ConfiguracionDelLocal antes = dto(local);
        local.cambiarMinutosInactividad(nuevos);
        if (antes.minutosInactividadSesion() != nuevos) {
            locales.guardar(local);
            auditor.registrar(local.getId(), usuario.usuarioId(), ACCION, ENTIDAD, local.getId(), antes, dto(local));
        }
        return dto(local);
    }

    /** NULL, el campo ausente, un decimal o un número que no entra en un int dan el 400 con el rango. */
    private static int entero(BigDecimal minutos) {
        if (minutos == null) {
            throw new SolicitudInvalidaException(Local.MINUTOS_FUERA_DE_RANGO);
        }
        try {
            return minutos.intValueExact();
        } catch (ArithmeticException e) {
            throw new SolicitudInvalidaException(Local.MINUTOS_FUERA_DE_RANGO);
        }
    }

    private Local localDe(UsuarioAutenticado usuario) {
        if (usuario.localId() == null) throw new AccesoDenegadoException("Esta acción es de un local");
        return locales.buscarPorId(usuario.localId())
                .orElseThrow(() -> new NoEncontradoException("El local no existe"));
    }

    private static ConfiguracionDelLocal dto(Local local) {
        return new ConfiguracionDelLocal(local.getMinutosInactividadSesion());
    }

    public record ConfiguracionDelLocal(int minutosInactividadSesion) { }
}
