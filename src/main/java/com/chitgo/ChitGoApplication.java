package com.chitgo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import com.chitgo.compartido.aplicacion.ReglasDelNegocio;

/**
 * Un monolito modular con arquitectura hexagonal: seis módulos (compartido, usuarios, menu, pedidos, reportes y
 * auditoria), cada uno con dominio, aplicacion e infraestructura. El dominio declara los puertos que necesita, como
 * PedidoRepository o PublicadorDeEventos, y la infraestructura los implementa; así los services se prueban sin base.
 * Toda búsqueda por id recibe el local, y un recurso de otro local da 404, como si no existiera (RNF-10).
 *
 * <p>Dos simplificaciones a propósito: las entidades del dominio llevan las anotaciones de JPA, en vez de un modelo
 * de persistencia aparte con su conversión, que repetiría más de quince clases; y los controllers llaman a los
 * services sin una interfaz de entrada en el medio. Las reglas siguen en los métodos del dominio, que no depende de
 * Spring Web ni del WebSocket, y reciben la hora como parámetro: la da el puerto Reloj, no el reloj del sistema.
 */
@SpringBootApplication
@EnableConfigurationProperties(ReglasDelNegocio.class)
public class ChitGoApplication {

    public static void main(String[] args) {
        SpringApplication.run(ChitGoApplication.class, args);
    }
}
