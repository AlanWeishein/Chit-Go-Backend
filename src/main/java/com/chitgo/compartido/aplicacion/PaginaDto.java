package com.chitgo.compartido.aplicacion;

import java.util.List;
import com.chitgo.compartido.dominio.SolicitudInvalidaException;

/** Contrato común de listados; page empieza en cero. */
public record PaginaDto<T>(List<T> contenido, int page, int size, long totalElementos, int totalPaginas) {
    /** El 400 de la sección 1 del contrato, el mismo que GET /admin/empleados (alineado en la ST-42). */
    public static final String PAGINA_INVALIDA = "La página o el tamaño no son válidos";

    public static void validar(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new SolicitudInvalidaException(PAGINA_INVALIDA);
        }
    }

    public static <T> PaginaDto<T> de(List<T> contenido, int page, int size, long total) {
        validar(page, size);
        return new PaginaDto<>(List.copyOf(contenido), page, size, total, (int) ((total + size - 1) / size));
    }
}
