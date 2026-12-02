package com.chitgo.pedidos.dominio;

/**
 * Cuántas mesas activas tiene un local y cuántas de ellas están inhabilitadas (ST-42). Las dadas de baja no
 * cuentan.
 */
public record ResumenDeMesas(long total, long inhabilitadas) { }
