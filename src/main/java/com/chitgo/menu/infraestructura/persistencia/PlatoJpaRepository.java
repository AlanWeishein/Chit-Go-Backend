package com.chitgo.menu.infraestructura.persistencia;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.chitgo.menu.dominio.Plato;

interface PlatoJpaRepository extends JpaRepository<Plato, Long> {

    /**
     * Con la categoría y las etiquetas en la misma consulta (JOIN FETCH). DISTINCT porque el JOIN con las etiquetas
     * repite el plato una vez por etiqueta; LEFT para que entren los platos que no tienen ninguna.
     */
    @Query("SELECT DISTINCT p FROM Plato p JOIN FETCH p.categoria "
            + "LEFT JOIN FETCH p.platoEtiquetas pe LEFT JOIN FETCH pe.etiqueta "
            + "WHERE p.localId = :localId AND p.activo = TRUE")
    List<Plato> activosConEtiquetas(@Param("localId") Long localId);

    List<Plato> findByLocalIdAndIdIn(Long localId, Collection<Long> ids);

    /** También los fuera de carta. El ORDER BY del nombre usa el collation de la base (ai_ci), como la carta. */
    @Query("SELECT DISTINCT p FROM Plato p JOIN FETCH p.categoria c "
            + "LEFT JOIN FETCH p.platoEtiquetas pe LEFT JOIN FETCH pe.etiqueta "
            + "WHERE p.localId = :localId ORDER BY c.orden, c.id, p.nombre, p.id")
    List<Plato> todosConEtiquetas(@Param("localId") Long localId);

    Optional<Plato> findByIdAndLocalId(Long id, Long localId);

    /**
     * P-14 (ST-42): los ids de una página de la carta del Admin, en el orden de todosConEtiquetas. Sin las etiquetas:
     * un JOIN FETCH de una colección con Pageable hace que Hibernate pagine en memoria (HHH90003004). El LIKE usa el
     * escape de Spring Data, así un % o un _ que escribe el Admin se busca tal cual; {@code q} vacío trae todos.
     */
    @Query(value = """
            SELECT p.id FROM Plato p JOIN p.categoria c
            WHERE p.localId = :localId AND (:categoriaId IS NULL OR c.id = :categoriaId)
              AND p.nombre LIKE %:#{escape(#q)}% ESCAPE :#{escapeCharacter()}
            ORDER BY c.orden, c.id, p.nombre, p.id
            """,
            countQuery = """
            SELECT COUNT(p) FROM Plato p
            WHERE p.localId = :localId AND (:categoriaId IS NULL OR p.categoria.id = :categoriaId)
              AND p.nombre LIKE %:#{escape(#q)}% ESCAPE :#{escapeCharacter()}
            """)
    Page<Long> paginaDeIds(@Param("localId") Long localId, @Param("categoriaId") Long categoriaId,
            @Param("q") String q, Pageable pageable);

    /** Los platos de esa página, con la categoría y las etiquetas. Vuelven sin orden: lo pone el adapter. */
    @Query("SELECT DISTINCT p FROM Plato p JOIN FETCH p.categoria "
            + "LEFT JOIN FETCH p.platoEtiquetas pe LEFT JOIN FETCH pe.etiqueta "
            + "WHERE p.localId = :localId AND p.id IN :ids")
    List<Plato> conEtiquetas(@Param("localId") Long localId, @Param("ids") Collection<Long> ids);

    /** Por cada categoría con platos: su id, cuántos tiene y cuántos están fuera de carta. */
    @Query("SELECT p.categoria.id, COUNT(p), SUM(CASE WHEN p.activo = FALSE THEN 1 ELSE 0 END) FROM Plato p "
            + "WHERE p.localId = :localId GROUP BY p.categoria.id")
    List<Object[]> contarPorCategoria(@Param("localId") Long localId);
}
