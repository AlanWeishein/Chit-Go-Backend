package com.chitgo.usuarios.infraestructura.web;

import java.math.BigDecimal;

/**
 * Cuerpo de {@code PUT /admin/local/config}. BigDecimal y no Integer: con un entero, Jackson pasa el 10.5 a 10 sin
 * avisar, y el 10.5 tiene que dar 400 (ST-43).
 */
public record ConfiguracionDelLocalRequest(BigDecimal minutosInactividadSesion) {
}
