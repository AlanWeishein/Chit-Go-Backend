-- ST-43: el Admin y el Gerente/Dueño ven el QR y el link de staff y el link de caja en la sección Accesos (RF-13, 02/12).
-- Permiso propio porque el Gerente no tiene local.configurar, y dárselo le abriría el PUT del T de inactividad.
-- Sin tocar la V2: Flyway compara su checksum. Quedan GERENTE_DUENO 4 y ADMIN 9.
INSERT INTO permiso (codigo, descripcion) VALUES
    ('local.ver_accesos', 'Ver el QR y el link de staff y el link de caja del local (RF-13)');

INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id FROM rol r CROSS JOIN permiso p
WHERE r.codigo IN ('ADMIN', 'GERENTE_DUENO') AND p.codigo = 'local.ver_accesos';
