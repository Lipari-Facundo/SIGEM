-- Excepción al control del móvil registrada por el enfermero en su guardia.
-- Permite aceptar un incidente sin haber completado el control; se limpia al finalizar la atención,
-- así el control vuelve a ser obligatorio antes del siguiente incidente.
ALTER TABLE guardias
    ADD COLUMN IF NOT EXISTS motivo_excepcion_control VARCHAR(500);

ALTER TABLE guardias
    ADD COLUMN IF NOT EXISTS fecha_excepcion_control TIMESTAMP;
