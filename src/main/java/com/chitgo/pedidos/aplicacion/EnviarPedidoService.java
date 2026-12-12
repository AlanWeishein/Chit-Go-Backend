package com.chitgo.pedidos.aplicacion;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.chitgo.compartido.dominio.AccesoDenegadoException;
import com.chitgo.compartido.dominio.ConflictoDeConcurrenciaException;
import com.chitgo.compartido.dominio.NoEncontradoException;
import com.chitgo.compartido.dominio.ReglaDeNegocioException;
import com.chitgo.compartido.dominio.Reloj;
import com.chitgo.compartido.dominio.SolicitudInvalidaException;
import com.chitgo.menu.dominio.Plato;
import com.chitgo.menu.dominio.puertos.CartaRepository;
import com.chitgo.pedidos.aplicacion.dto.ItemSolicitado;
import com.chitgo.pedidos.aplicacion.dto.ResultadoDeEnvio;
import com.chitgo.pedidos.dominio.ClienteSesion;
import com.chitgo.pedidos.dominio.Cuenta;
import com.chitgo.pedidos.dominio.EstadoCuenta;
import com.chitgo.pedidos.dominio.EventoTiempoReal;
import com.chitgo.pedidos.dominio.ItemPedido;
import com.chitgo.pedidos.dominio.Pedido;
import com.chitgo.pedidos.dominio.PedidoDuplicadoException;
import com.chitgo.pedidos.dominio.TipoEvento;
import com.chitgo.pedidos.dominio.puertos.ClienteSesionRepository;
import com.chitgo.pedidos.dominio.puertos.CuentaRepository;
import com.chitgo.pedidos.dominio.puertos.PedidoRepository;
import com.chitgo.pedidos.dominio.puertos.PublicadorDeEventos;

/**
 * HU-02: enviar el pedido. Solo la sesión iniciadora, con el precio del servidor, e idempotente por uuidCliente.
 *
 * <p>No lleva {@code @Transactional}: usa dos transacciones a propósito. Si dos envíos iguales llegan a la vez,
 * el segundo INSERT rompe el UNIQUE de uuid_cliente y esa transacción queda deshecha; recién entonces se abre
 * otra, de lectura, para devolverle al segundo el pedido que ganó.
 */
@Service
public class EnviarPedidoService {

    private final ClienteSesionRepository sesiones;
    private final CuentaRepository cuentas;
    private final PedidoRepository pedidos;
    private final CartaRepository carta;
    private final PublicadorDeEventos eventos;
    private final ArmadorDePedidos armador;
    private final Reloj reloj;
    private final TransactionTemplate escritura; // intnta guardar el pedido. Si choca con el UNIQUE, hace rollback y termina
    private final TransactionTemplate lectura; // se abre despues, en el catch, busca el pedido ganador por su uuidCliente y lo devuelve con 200

    /*
    Esta clase no lleva @Trasacctional: usa dos transacciones aproposito. Por qué? Por si dos envios llegana  la vez.Los dos ven que no existen e intentan insertarlo
    Cuando un INSERT falla, esa transaccion queda arruidana: solo puede hacer rollback.Pero al segundo hay que devolverle el pedido que gano, y para lerrlo hace falta
    una trasaccion nueva y sana
     */


    public EnviarPedidoService(ClienteSesionRepository sesiones, CuentaRepository cuentas, PedidoRepository pedidos,
            CartaRepository carta, PublicadorDeEventos eventos, ArmadorDePedidos armador, Reloj reloj,
            PlatformTransactionManager transacciones) {
        this.sesiones = sesiones;
        this.cuentas = cuentas;
        this.pedidos = pedidos;
        this.carta = carta;
        this.eventos = eventos;
        this.armador = armador;
        this.reloj = reloj;
        this.escritura = new TransactionTemplate(transacciones);
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
    }

    public ResultadoDeEnvio enviar(String tokenSesion, UUID uuidCliente, List<ItemSolicitado> solicitados) {
        try {
            return escritura.execute(estado -> enviarEnTransaccion(tokenSesion, uuidCliente, solicitados));
        } catch (PedidoDuplicadoException e) {
            return lectura.execute(estado -> {
                ClienteSesion sesion = sesionDe(tokenSesion);
                Pedido ganador = pedidos.buscarPorUuidCliente(uuidCliente.toString()).orElseThrow(() -> e);
                return reintento(ganador, sesion);
            });
        } catch (ConflictoDeConcurrenciaException e) {
            // Subir la versión de la cuenta (opción A) hace que un doble toque del mismo pedido choque en la cuenta
            // antes que en el UNIQUE de uuid_cliente. Si el que ganó guardó ese uuid, es un reintento: se devuelve su
            // pedido con 200 (RNF-09). Si no, es un choque con el cierre de la cuenta u otro envío: 409.
            return lectura.execute(estado -> {
                ClienteSesion sesion = sesionDe(tokenSesion);
                Pedido ganador = pedidos.buscarPorUuidCliente(uuidCliente.toString()).orElseThrow(() -> e);
                return reintento(ganador, sesion);
            });
        }
    }

    private ResultadoDeEnvio enviarEnTransaccion(String tokenSesion, UUID uuidCliente, List<ItemSolicitado> solicitados) {
        ClienteSesion sesion = sesionDe(tokenSesion); // la sesion por el token
        // El servidor lo controla aunque la app no muestre el carrito (CP-01-03).
        if (!sesion.isEsIniciador()) {
            throw new AccesoDenegadoException("Solo quien abrió la cuenta puede hacer pedidos"); // si no es inciador salta la exepcion
        }
        if (uuidCliente == null) {
            throw new SolicitudInvalidaException("Falta el identificador del pedido"); // se verifica que venga el uuidCliente 400
        }
        if (solicitados == null || solicitados.isEmpty()) {
            throw new SolicitudInvalidaException("El pedido no tiene platos"); // si el pedido no tiene platos 400
        }

        Optional<Pedido> existente = pedidos.buscarPorUuidCliente(uuidCliente.toString()); // Si ya existe un pedido con ese uuidCliente, no crea otro: devuelve ese (reintento)
        if (existente.isPresent()) {
            return reintento(existente.get(), sesion);
        }

        Cuenta cuenta = sesion.getCuenta();
        if (!cuenta.aceptaPedidos()) {
            throw new ReglaDeNegocioException("La cuenta de esta mesa ya se cerró"); // que la cuenta acepte pedidos (basicamente que no este cerrada) 409. Es por si el front falla
        }

        Instant ahora = reloj.ahora();
        Long localId = sesion.getLocalId();
        Pedido pedido = new Pedido(localId, cuenta, sesion, uuidCliente.toString(), ahora);
        agregarItems(pedido, localId, solicitados);// busca los platos del local en la base y pone el precio de la base no el que le mande el front

        // La cuenta se escribe ANTES del pedido: su UPDATE toma el lock de la fila y el INSERT del pedido (cuya FK toma
        // un lock compartido sobre la cuenta) no puede trabarse con otro envío ni con el cierre.
        // Con la cuenta solicitada se puede seguir pidiendo: vuelve a Abierta y se avisa a Caja (06/10). Si no, se sube
        // igual la versión de la cuenta: así un envío y el cierre chocan con el @Version y el segundo recibe 409 (30/10).
        boolean reabierta = cuenta.reabrirSiEstabaSolicitada();
        if (reabierta) {
            cuentas.guardar(cuenta);
        } else {
            cuentas.subirVersion(cuenta); // toca la cuenta antes de insetar el pedido. Si estaba "Solicitada", la reabre sino, le suve la version
        }
        Pedido guardado = pedidos.guardar(pedido);

        Long mesaId = cuenta.getMesa().getId();
        if (reabierta) {
            eventos.aCaja(localId, EventoTiempoReal.de(TipoEvento.CUENTA_REABIERTA, guardado.getId(), mesaId,
                    EstadoCuenta.ABIERTA.name(), null, ahora));
        }
        eventos.aCaja(localId, EventoTiempoReal.de(TipoEvento.PEDIDO_ENVIADO, guardado.getId(), mesaId,
                guardado.getEstado().name(), null, ahora)); // guarda el pedido y avisa a caja por WebSocket (PEDIDO_ENVIADO). Loque hace que aparezca el pedido en la tablet sin recargar
        return new ResultadoDeEnvio(armador.aDto(guardado, armador.nombresDePlatos(localId, List.of(guardado))), true);
    }

    private ResultadoDeEnvio reintento(Pedido existente, ClienteSesion sesion) {
        if (!existente.getClienteSesion().getId().equals(sesion.getId())) {
            throw new AccesoDenegadoException("Ese pedido es de otra sesión");
        }
        return new ResultadoDeEnvio(
                armador.aDto(existente, armador.nombresDePlatos(sesion.getLocalId(), List.of(existente))), false);
    }

    private ClienteSesion sesionDe(String tokenSesion) {
        return sesiones.buscarPorToken(tokenSesion == null ? "" : tokenSesion)
                .orElseThrow(() -> new AccesoDenegadoException("La sesión no es válida"));
    }

    /** El precio y la disponibilidad los pone el servidor: nunca se confía en lo que manda la app. */
    private void agregarItems(Pedido pedido, Long localId, List<ItemSolicitado> solicitados) {
        List<Long> ids = solicitados.stream().map(ItemSolicitado::platoId).distinct().toList();
        Map<Long, Plato> platos = carta.buscarPorIds(localId, ids).stream() // como el plato se filtra por local un id de otro restaurante no aparece en el mapa
                .collect(Collectors.toMap(Plato::getId, Function.identity()));
        for (ItemSolicitado s : solicitados) {
            Plato plato = platos.get(s.platoId());
            if (plato == null) {
                throw new NoEncontradoException("El plato " + s.platoId() + " no existe");
            }
            if (!plato.isActivo()) {
                throw new ReglaDeNegocioException(
                        "\"" + plato.getNombre() + "\" ya no está disponible. Sacalo del carrito para seguir."); // si el plato ya no esta activo 409 con el nombre del plato
            }
            new ItemPedido(localId, pedido, plato.getId(), (short) s.cantidad(), plato.getPrecio(), s.observacion()); // El precio se saca de la base de datos y queda congelado por si alguien despues le cambie el precio el precio se el que se vio
        }
    }
}
