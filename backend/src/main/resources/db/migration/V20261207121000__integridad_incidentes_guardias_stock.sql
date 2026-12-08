-- Integridad de datos (preparación del examen final).
-- Todas las restricciones fueron verificadas contra una copia de producción (0 filas en conflicto).
-- La unicidad "una guardia ACTIVA por móvil" queda para la migración de turnos: hoy hay guardias viejas sin cerrar.

-- Número de incidente único (se genera como MAX + 1).
CREATE UNIQUE INDEX IF NOT EXISTS uk_incidentes_numero ON incidentes (numero_incidente);

-- Un enfermero/coordinador no puede tener dos guardias activas a la vez.
CREATE UNIQUE INDEX IF NOT EXISTS uk_guardias_activa_por_usuario
    ON guardias (enfermero_id) WHERE estado = 'ACTIVA';

-- Cantidades de stock nunca negativas.
ALTER TABLE movil_insumo
    ADD CONSTRAINT ck_movil_insumo_cantidad_no_negativa CHECK (cantidad_actual >= 0);
ALTER TABLE stock_deposito_central
    ADD CONSTRAINT ck_stock_deposito_cantidades_no_negativas CHECK (cantidad_actual >= 0 AND cantidad_minima >= 0);
ALTER TABLE stock_estandar_movil
    ADD CONSTRAINT ck_stock_estandar_cantidad_no_negativa CHECK (cantidad_recomendada >= 0);
ALTER TABLE consumo_insumo
    ADD CONSTRAINT ck_consumo_insumo_cantidad_positiva CHECK (cantidad > 0);
ALTER TABLE solicitud_reposicion_item
    ADD CONSTRAINT ck_solicitud_item_cantidades CHECK (
        cantidad_solicitada > 0 AND (cantidad_entregada IS NULL OR cantidad_entregada >= 0));
