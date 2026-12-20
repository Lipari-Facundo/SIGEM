-- El historial de equipos mostraba los mantenimientos a las 00:00 UTC (21:00 en Argentina) porque
-- solo se guardaba la fecha de realización. Se agrega el momento real en que se registró.
-- Se agrega en dos pasos para que las filas existentes queden en NULL (no se conoce su hora real;
-- un DEFAULT en el ADD COLUMN les pondría a todas la hora de esta migración). La tabla tiene un
-- trigger que impide UPDATE, así que no se completan datos viejos: el backend usa la hora del
-- movimiento asociado si lo hay, y si no, muestra solo la fecha.
ALTER TABLE mantenimientos_equipos
    ADD COLUMN IF NOT EXISTS fecha_registro timestamp;

ALTER TABLE mantenimientos_equipos
    ALTER COLUMN fecha_registro SET DEFAULT (now() AT TIME ZONE 'UTC');
