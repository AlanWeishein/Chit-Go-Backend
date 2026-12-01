-- Corrección del profe para el final (ST-38): la falta de materia prima la sabe la cocina, no la caja.
-- Cocina marca los platos como no disponibles (28/11) y cancela los pedidos afectados (30/11); el Admin sigue de respaldo.
-- Sin tocar la V2: Flyway compara su checksum. Quedan CAJA 4 y COCINA 3.
INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r CROSS JOIN permiso p
WHERE r.codigo = 'COCINA' AND p.codigo IN ('plato.cambiar_disponibilidad', 'pedido.cancelar');

DELETE rp FROM rol_permiso rp
JOIN rol r ON r.id = rp.rol_id
JOIN permiso p ON p.id = rp.permiso_id
WHERE r.codigo = 'CAJA' AND p.codigo = 'plato.cambiar_disponibilidad';
