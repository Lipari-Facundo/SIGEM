-- La excepción al control del móvil vale para un solo incidente: se guarda cuál la usó
-- y, en el incidente, el motivo con el que se aceptó sin control (queda para auditoría).
ALTER TABLE guardias
    ADD COLUMN IF NOT EXISTS incidente_excepcion_id BIGINT;
ALTER TABLE incidentes
    ADD COLUMN IF NOT EXISTS motivo_excepcion_control VARCHAR(500);
