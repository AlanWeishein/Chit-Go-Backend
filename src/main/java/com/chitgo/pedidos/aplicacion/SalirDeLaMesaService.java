package com.chitgo.pedidos.aplicacion;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.chitgo.compartido.dominio.AccesoDenegadoException;
import com.chitgo.compartido.dominio.ReglaDeNegocioException;
import com.chitgo.compartido.dominio.Reloj;
import com.chitgo.pedidos.dominio.ClienteSesion;
import com.chitgo.pedidos.dominio.Cuenta;
import com.chitgo.pedidos.dominio.EventoTiempoReal;
import com.chitgo.pedidos.dominio.Mesa;
import com.chitgo.pedidos.dominio.TipoEvento;
import com.chitgo.pedidos.dominio.puertos.ClienteSesionRepository;
import com.chitgo.pedidos.dominio.puertos.MesaRepository;
import com.chitgo.pedidos.dominio.puertos.PublicadorDeEventos;
import com.chitgo.pedidos.dominio.puertos.SesionesConectadas;

/** ST-36: el anfitrión se va de la mesa y el rol pasa a la sesión conectada más vieja de la cuenta. */
@Service
public class SalirDeLaMesaService {

    static final String SESION_NO_VALIDA = "La sesión no es válida";
    static final String SOLO_EL_ANFITRION = "Solo quien tiene la mesa puede irse";
    static final String CUENTA_CERRADA = "La cuenta de esta mesa ya se cerró";
    static final String NADIE_CONECTADO = "No hay nadie más conectado en la mesa. "
            + "Pedile a alguien que abra la carta para pasarle la mesa.";

    private final MesaRepository mesas;
    private final ClienteSesionRepository sesiones;
    private final SesionesConectadas conectadas;
    private final PublicadorDeEventos eventos;
    private final Reloj reloj;

    public SalirDeLaMesaService(MesaRepository mesas, ClienteSesionRepository sesiones,
            SesionesConectadas conectadas, PublicadorDeEventos eventos, Reloj reloj) {
        this.mesas = mesas;
        this.sesiones = sesiones;
        this.conectadas = conectadas;
        this.eventos = eventos;
        this.reloj = reloj;
    }

    @Transactional
    public void salir(String tokenSesion) {
        String token = tokenSesion == null ? "" : tokenSesion;
        // Lo primero que se lee: la fila de la mesa queda bloqueada, y la sesión y el rol se leen ya con el lock
        // puesto. Un "Me voy" y un escaneo (o dos "Me voy") se hacen de a uno.
        Mesa mesa = mesas.buscarPorTokenDeSesionParaSalir(token)
                .orElseThrow(() -> new AccesoDenegadoException(SESION_NO_VALIDA));
        ClienteSesion sesion = sesiones.buscarPorToken(token)
                .orElseThrow(() -> new AccesoDenegadoException(SESION_NO_VALIDA));
        if (!sesion.isEsIniciador()) {
            throw new AccesoDenegadoException(SOLO_EL_ANFITRION);
        }
        Cuenta cuenta = sesion.getCuenta();
        if (!cuenta.aceptaPedidos()) {
            throw new ReglaDeNegocioException(CUENTA_CERRADA);
        }

        List<ClienteSesion> deLaCuenta = sesiones.listarDeLaCuenta(cuenta.getId());
        // La más vieja de las conectadas, sin contar la propia; si empatan en creadoEn, la de menor id.
        Optional<ClienteSesion> nuevo = deLaCuenta.stream()
                .filter(s -> !s.getId().equals(sesion.getId()))
                .filter(s -> conectadas.estaConectada(s.getTokenSesion()))
                .min(Comparator.comparing(ClienteSesion::getCreadoEn,
                        Comparator.nullsLast(Comparator.<Instant>naturalOrder()))
                        .thenComparing(ClienteSesion::getId));
        if (nuevo.isEmpty()) {
            // La cuenta nunca queda sin anfitrión: no cambia nada y no sale ningún evento.
            throw new ReglaDeNegocioException(NADIE_CONECTADO);
        }

        sesion.dejarDeSerAnfitrion();
        nuevo.get().pasarAnfitrion();
        sesiones.guardar(sesion);
        sesiones.guardar(nuevo.get());

        EventoTiempoReal aviso = EventoTiempoReal.deCuenta(TipoEvento.CAMBIO_DE_ANFITRION, cuenta.getId(),
                mesa.getId(), null, reloj.ahora());
        for (ClienteSesion s : deLaCuenta) {
            eventos.aCliente(s.getTokenSesion(), aviso);
        }
    }
}
