package com.chitgo.pedidos.aplicacion.dto;

/** GET /admin/mesas/resumen (ST-42): la bajada de P-15 y la tarjeta "Mesas habilitadas" del Dashboard. */
public record MesasResumenDto(long total, long inhabilitadas) { }
