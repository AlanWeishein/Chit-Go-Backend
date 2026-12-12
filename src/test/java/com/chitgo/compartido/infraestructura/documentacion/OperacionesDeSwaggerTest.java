package com.chitgo.compartido.infraestructura.documentacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cada endpoint que muestra Swagger tiene su resumen (ST-47): sin @Operation, springdoc lo lista solo con el método y
 * la ruta. Los controllers con @Hidden no entran. No levanta Spring: lee las clases.
 */
class OperacionesDeSwaggerTest {

    /** Por ahora, los paquetes de la tarea 1 de la ST-47. La tarea 2 lo cambia por "com.chitgo". */
    private static final String[] PAQUETES = {"com.chitgo.usuarios", "com.chitgo.reportes", "com.chitgo.auditoria",
            "com.chitgo.compartido"};

    @Test
    void cadaEndpointTieneUnOperationConResumen() throws Exception {
        List<String> endpoints = new ArrayList<>();
        List<String> sinResumen = new ArrayList<>();

        for (Class<?> controller : controllers()) {
            if (controller.isAnnotationPresent(Hidden.class)) {
                continue;
            }
            for (Method metodo : controller.getDeclaredMethods()) {
                // @GetMapping, @PostMapping, @PutMapping, @PatchMapping y @DeleteMapping llevan @RequestMapping.
                if (!AnnotatedElementUtils.hasAnnotation(metodo, RequestMapping.class)) {
                    continue;
                }
                String nombre = controller.getSimpleName() + "." + metodo.getName();
                endpoints.add(nombre);
                Operation operacion = metodo.getAnnotation(Operation.class);
                if (operacion == null || operacion.summary().isBlank()) {
                    sinResumen.add(nombre);
                }
            }
        }

        assertThat(endpoints).isNotEmpty();
        assertThat(sinResumen).as("endpoints sin @Operation (o con el summary vacío)").isEmpty();
    }

    /** Las clases con @RestController de los paquetes de {@link #PAQUETES}. */
    private static List<Class<?>> controllers() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider escaner = new ClassPathScanningCandidateComponentProvider(false);
        escaner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        List<Class<?>> clases = new ArrayList<>();
        for (String paquete : PAQUETES) {
            for (BeanDefinition definicion : escaner.findCandidateComponents(paquete)) {
                clases.add(ClassUtils.forName(definicion.getBeanClassName(),
                        OperacionesDeSwaggerTest.class.getClassLoader()));
            }
        }
        return clases;
    }
}
