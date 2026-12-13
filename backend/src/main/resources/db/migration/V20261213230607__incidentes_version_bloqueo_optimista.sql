-- Bloqueo optimista de incidentes: el cierre automático de guardias y las acciones del enfermero
-- o del despachador pueden cambiar el mismo incidente a la vez; con la versión, la segunda escritura
-- falla en lugar de pisar a la primera.
ALTER TABLE incidentes
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
