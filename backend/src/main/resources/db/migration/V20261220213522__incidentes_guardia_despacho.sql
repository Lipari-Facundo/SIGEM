-- Guardia del Despachador: cada incidente nuevo queda asociado a la guardia de despacho (tipo
-- DESPACHO en guardias.tipo_guardia, varchar sin restricción) del despachador que lo registró.
-- Cambio aditivo: columna nullable; los incidentes anteriores quedan sin guardia de despacho
-- (se muestran como "Sin guardia registrada") y no se completan a mano.
ALTER TABLE incidentes
    ADD COLUMN IF NOT EXISTS guardia_despacho_id bigint;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_incidentes_guardia_despacho'
    ) THEN
        ALTER TABLE incidentes
            ADD CONSTRAINT fk_incidentes_guardia_despacho
            FOREIGN KEY (guardia_despacho_id) REFERENCES guardias(id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_incidentes_guardia_despacho ON incidentes(guardia_despacho_id);
