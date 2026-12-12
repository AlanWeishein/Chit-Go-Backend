package com.chitgo.pedidos.infraestructura.persistencia;

import java.util.Optional;
import java.util.List;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.chitgo.pedidos.dominio.Mesa;

interface MesaJpaRepository extends JpaRepository<Mesa, Long> {

    Optional<Mesa> findByTokenQrAndActivaTrue(String tokenQr);

    List<Mesa> findByLocalIdAndActivaTrueOrderByNumeroAscIdAsc(Long localId);

    /**
     * P-15 (ST-42): las activas del local con los números como números: primero los más cortos, así "3" va antes
     * que "21" y "A2" antes que "A10". No es un orden natural completo: "Terraza 1" va después de todos los cortos.
     */
    @Query(value = """
            SELECT m FROM Mesa m WHERE m.localId = :localId AND m.activa = TRUE
            ORDER BY LENGTH(m.numero), m.numero, m.id
            """,
            countQuery = "SELECT COUNT(m) FROM Mesa m WHERE m.localId = :localId AND m.activa = TRUE")
    Page<Mesa> paginaDeActivas(@Param("localId") Long localId, Pageable pageable);

    /** Cuántas activas del local van antes de esa mesa en el orden de paginaDeActivas. */
    @Query("""
            SELECT COUNT(m) FROM Mesa m WHERE m.localId = :localId AND m.activa = TRUE
              AND (LENGTH(m.numero) < LENGTH(:numero)
                OR (LENGTH(m.numero) = LENGTH(:numero)
                  AND (m.numero < :numero OR (m.numero = :numero AND m.id < :id))))
            """)
    long cuantasAntes(@Param("localId") Long localId, @Param("numero") String numero, @Param("id") Long id);

    /** Una fila: el total de activas del local y cuántas están inhabilitadas. */
    @Query("""
            SELECT COUNT(m), COALESCE(SUM(CASE WHEN m.inhabilitada = TRUE THEN 1 ELSE 0 END), 0)
            FROM Mesa m WHERE m.localId = :localId AND m.activa = TRUE
            """)
    List<Object[]> resumen(@Param("localId") Long localId);

    Optional<Mesa> findByIdAndLocalId(Long id, Long localId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Mesa m WHERE m.id = :id AND m.localId = :localId")
    Optional<Mesa> paraGestionar(@Param("id") Long id, @Param("localId") Long localId);

    @Lock(LockModeType.PESSIMISTIC_WRITE) // lo que hace este lock en PESSIMISTIC_WRITE es cuando escanee dos cel a la vez al segundo lo pone en espera
    @Query("SELECT m FROM Mesa m WHERE m.tokenQr = :tokenQr AND m.activa = TRUE")
    Optional<Mesa> buscarParaAbrirCuenta(@Param("tokenQr") String tokenQr);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Mesa m WHERE m.id = "
            + "(SELECT s.cuenta.mesa.id FROM ClienteSesion s WHERE s.tokenSesion = :tokenSesion)")
    Optional<Mesa> buscarParaSalir(@Param("tokenSesion") String tokenSesion);
}
