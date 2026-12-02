package com.chitgo.pedidos.dominio.puertos;

import java.util.Optional;
import java.util.List;

import com.chitgo.pedidos.dominio.Mesa;
import com.chitgo.pedidos.dominio.ResumenDeMesas;
import com.chitgo.compartido.dominio.PaginaDe;

public interface MesaRepository {

    Optional<Mesa> buscarPorTokenQr(String tokenQr);

    /**
     * Igual, pero bloquea la fila hasta el fin de la transacción: dos escaneos a la vez de una mesa libre se
     * hacen de a uno y se abre una sola cuenta.
     */
    Optional<Mesa> buscarPorTokenQrParaAbrirCuenta(String tokenQr);

    /**
     * La mesa de la cuenta de esa sesión, con el mismo lock que el escaneo: un "Me voy" y un escaneo se hacen de
     * a uno. Vacío si el token no existe. Tiene que ser lo primero que se lee en la transacción.
     */
    Optional<Mesa> buscarPorTokenDeSesionParaSalir(String tokenSesion);

    List<Mesa> listarDelLocal(Long localId);

    Optional<Mesa> buscarPorId(Long id, Long localId);

    /** El mismo lock que el escaneo: no se inhabilita ni se da de baja mientras se abre una cuenta. */
    Optional<Mesa> buscarPorIdParaGestionar(Long id, Long localId);

    /** Las activas del local, por largo del número, número e id (ST-42): "3" antes que "21". */
    PaginaDe<Mesa> pagina(Long localId, int page, int size);

    /** Cuántas activas de su local van antes que esa en el orden de {@link #pagina}. */
    long cuantasAntes(Mesa mesa);

    /** El total de activas del local y cuántas están inhabilitadas. */
    ResumenDeMesas resumen(Long localId);

    Mesa guardar(Mesa mesa);
}
