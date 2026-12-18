-- Eliminar un móvil fallaba siempre que tuviera historial (guardias, controles, incidentes,
-- movimientos de equipos): las claves foráneas lo impiden. Se reemplaza por una baja lógica que
-- conserva el historial y registra cuándo y por qué se dio de baja. Un móvil dado de baja tiene
-- fecha_baja no nula. Cambio aditivo: columnas nullable, las filas existentes quedan activas.
ALTER TABLE moviles
    ADD COLUMN IF NOT EXISTS fecha_baja timestamp;

ALTER TABLE moviles
    ADD COLUMN IF NOT EXISTS motivo_baja varchar(500);
