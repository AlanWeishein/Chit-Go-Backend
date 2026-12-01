package com.chitgo.usuarios.infraestructura.persistencia;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.chitgo.usuarios.dominio.puertos.PermisosPorRol;

/**
 * Los permisos que el adaptador leyó al arrancar, contra los de V2__roles_y_permisos.sql con lo que cambió
 * V11__disponibilidad_a_cocina.sql (ST-38), en el MySQL del Compose. Los totales del comentario de la V2 quedaron
 * viejos: valen los de acá. Con el perfil dev, como GrafoCompletoPersistenciaTest, porque con la seed aplicada Flyway no valida sin db/dev.
 */
@SpringBootTest
@ActiveProfiles("dev")
class PermisosPorRolAdapterTest {

    @Autowired
    private PermisosPorRol permisosPorRol;

    @Test
    void cajaTieneExactamenteSusCuatroPermisosSinLaDisponibilidad() {
        // La V11 le sacó plato.cambiar_disponibilidad; conserva pedido.cancelar para Pedidos aprobados (P-36).
        assertThat(permisosPorRol.de("CAJA")).containsExactlyInAnyOrder(
                "pedido.cancelar", "pedido.aprobar_rechazar", "pedido.priorizar", "cuenta.cerrar");
    }

    @Test
    void cocinaTieneLaColaLaDisponibilidadYLaCancelacion() {
        assertThat(permisosPorRol.de("COCINA")).containsExactlyInAnyOrder(
                "pedido.cambiar_estado_cocina", "plato.cambiar_disponibilidad", "pedido.cancelar");
    }

    @Test
    void elAdminSigueDeRespaldoConLaDisponibilidad() {
        assertThat(permisosPorRol.de("ADMIN")).contains("plato.cambiar_disponibilidad", "pedido.cancelar");
    }

    @Test
    void unRolQueNoExisteNoTieneNingunPermiso() {
        assertThat(permisosPorRol.de("NO_EXISTE")).isNotNull().isEmpty();
    }

    @Test
    void superadminTieneSoloLosDosPermisosDelPrototipoYSinHerencia() {
        assertThat(permisosPorRol.de("SUPERADMIN")).containsExactlyInAnyOrder("local.crear", "gerente.desbloquear");
        for (String rol : java.util.List.of("ADMIN", "GERENTE_DUENO", "MOZO", "CAJA", "COCINA")) {
            assertThat(permisosPorRol.de(rol)).doesNotContain("local.crear", "gerente.desbloquear");
        }
    }
}
