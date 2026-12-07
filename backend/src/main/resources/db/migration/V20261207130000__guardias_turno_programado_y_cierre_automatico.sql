-- Fase 2: turnos con horario real y cierre automático de guardias.

ALTER TABLE guardias ADD COLUMN IF NOT EXISTS fecha_fin_programada TIMESTAMP;
ALTER TABLE guardias ADD COLUMN IF NOT EXISTS turno_excedido BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE guardias ADD COLUMN IF NOT EXISTS cierre_automatico BOOLEAN NOT NULL DEFAULT FALSE;

-- Guardias anteriores al catálogo: se estima el fin como inicio + duración del turno
-- (24 h para guardias completas 7-7 / 8-8, 12 h para el resto).
UPDATE guardias
SET fecha_fin_programada = fecha_inicio
    + CASE WHEN turno LIKE '%7-7%' OR turno LIKE '%8-8%' THEN INTERVAL '24 hours' ELSE INTERVAL '12 hours' END
WHERE fecha_fin_programada IS NULL;

-- Cierra las guardias activas ya vencidas sin incidentes activos asignados durante la guardia
-- (las demás las extiende y cierra la tarea programada).
UPDATE guardias g
SET estado = 'FINALIZADA',
    fecha_fin = g.fecha_fin_programada,
    cierre_automatico = TRUE
WHERE g.estado = 'ACTIVA'
  AND g.fecha_fin_programada < (NOW() AT TIME ZONE 'UTC')
  AND NOT EXISTS (
      SELECT 1 FROM incidentes i
      WHERE i.asignado_a_id = g.enfermero_id
        AND i.estado IN ('PENDIENTE', 'EN_PROCESO')
        AND i.fecha_asignacion >= g.fecha_inicio);

CREATE INDEX IF NOT EXISTS idx_guardias_estado_fin_programada ON guardias (estado, fecha_fin_programada);

-- Una sola guardia activa por móvil. Se crea solo si los datos ya lo cumplen, para no romper
-- el despliegue; en ese caso la regla la sigue aplicando GuardiaService.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT movil_id FROM guardias
        WHERE estado = 'ACTIVA' AND movil_id IS NOT NULL
        GROUP BY movil_id HAVING COUNT(*) > 1
    ) THEN
        CREATE UNIQUE INDEX IF NOT EXISTS uk_guardias_activa_por_movil
            ON guardias (movil_id) WHERE estado = 'ACTIVA' AND movil_id IS NOT NULL;
    END IF;
END $$;
