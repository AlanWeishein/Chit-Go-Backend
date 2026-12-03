package com.chitgo.compartido.infraestructura.documentacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cada controller nuevo entra a Swagger con su sección (ST-44): sin @Tag, springdoc lo muestra con el nombre de la
 * clase ("caja-controller"). Los que no van a Swagger llevan @Hidden. No levanta Spring: lee las clases.
 */
class TagsDeSwaggerTest {

    @Test
    void cadaControllerTieneUnTagConNombreYDescripcionOEstaEscondido() throws Exception {
        List<String> sinTag = new ArrayList<>();
        Map<String, String> descripcionPorNombre = new HashMap<>();
        List<String> descripcionesDistintas = new ArrayList<>();

        List<Class<?>> controllers = controllers();
        for (Class<?> controller : controllers) {
            if (controller.isAnnotationPresent(Hidden.class)) {
                continue;
            }
            Tag tag = controller.getAnnotation(Tag.class);
            if (tag == null || tag.name().isBlank() || tag.description().isBlank()) {
                sinTag.add(controller.getSimpleName());
                continue;
            }
            // Si dos controllers del mismo tag no dicen lo mismo, springdoc muestra dos secciones con el mismo nombre.
            String anterior = descripcionPorNombre.putIfAbsent(tag.name(), tag.description());
            if (anterior != null && !anterior.equals(tag.description())) {
                descripcionesDistintas.add(tag.name() + " en " + controller.getSimpleName());
            }
        }

        assertThat(controllers).isNotEmpty();
        assertThat(sinTag).as("controllers sin @Tag (o con el nombre o la descripción vacíos)").isEmpty();
        assertThat(descripcionesDistintas).as("tags con otra descripción que la de su primer controller").isEmpty();
    }

    @Test
    void elSuperadminNoApareceEnSwagger() throws Exception {
        assertThat(controllers()).filteredOn(c -> c.getSimpleName().equals("SuperadminController"))
                .singleElement()
                .satisfies(c -> assertThat(c.isAnnotationPresent(Hidden.class)).isTrue());
    }

    /** Las clases con @RestController de com.chitgo. Los @RestControllerAdvice no lo llevan y no entran. */
    private static List<Class<?>> controllers() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider escaner = new ClassPathScanningCandidateComponentProvider(false);
        escaner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        List<Class<?>> clases = new ArrayList<>();
        for (BeanDefinition definicion : escaner.findCandidateComponents("com.chitgo")) {
            clases.add(ClassUtils.forName(definicion.getBeanClassName(), TagsDeSwaggerTest.class.getClassLoader()));
        }
        return clases;
    }
}
