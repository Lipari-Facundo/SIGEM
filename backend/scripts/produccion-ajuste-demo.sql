-- AJUSTE de los datos de demostracion ya cargados en produccion por produccion-limpieza-y-demo.sql
-- (primera version). Lo ejecuta aplicar-ajuste-produccion.ps1. Una transaccion: si algo falla, no cambia nada.
-- Repetible: si no hay nada para corregir, no cambia nada.
--  1. Incidentes demo que cerraban despues del fin de su guardia: se adelantan (asignacion, llegada,
--     cierre y consumos) lo justo para que terminen 5 minutos antes del fin de la guardia.
--  2. Solicitudes demo rechazadas sin registro de rechazo en su historial: se agrega el RECHAZO.
--  3. Mantenimientos demo CORRECTIVO sin movimiento de envio/recepcion: pasan a PREVENTIVO.

\set ON_ERROR_STOP on
BEGIN;
SET LOCAL statement_timeout = '10min';

-- 1. Incidentes fuera de su guardia
CREATE TEMP TABLE incidentes_a_mover ON COMMIT DROP AS
SELECT i.id, (i.fecha_cierre - (g.fecha_fin - interval '5 minutes')) AS desfase
  FROM incidentes i
  JOIN guardias g ON g.enfermero_id = i.asignado_a_id AND g.movil_id = i.movil_id
                 AND i.fecha_asignacion >= g.fecha_inicio AND i.fecha_asignacion < g.fecha_fin
 WHERE i.descripcion LIKE '[demo]%' AND i.estado = 'FINALIZADO' AND i.fecha_cierre > g.fecha_fin;

UPDATE incidentes i SET fecha_asignacion = i.fecha_asignacion - m.desfase,
                        fecha_llegada_lugar = i.fecha_llegada_lugar - m.desfase,
                        fecha_cierre = i.fecha_cierre - m.desfase
  FROM incidentes_a_mover m WHERE m.id = i.id;
UPDATE consumo_insumo c SET fecha = c.fecha - m.desfase
  FROM incidentes_a_mover m WHERE m.id = c.incidente_id;
UPDATE notificaciones n SET fecha_creacion = n.fecha_creacion - m.desfase
  FROM incidentes_a_mover m WHERE m.id = n.incidente_id;
SELECT 'Incidentes adelantados dentro de su guardia: ' || count(*) AS ajuste FROM incidentes_a_mover;

-- 2. Rechazos sin historial
WITH nuevos AS (
  INSERT INTO solicitud_reposicion_gestion (solicitud_id, coordinador_id, accion, detalle, observaciones, fecha)
  SELECT s.id, s.usuario_ultima_gestion_id, 'RECHAZO', 'Solicitud rechazada', s.motivo_resolucion, s.fecha_ultima_gestion
    FROM solicitud_reposicion s
   WHERE s.observaciones LIKE '[demo]%' AND s.estado = 'RECHAZADA' AND s.usuario_ultima_gestion_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM solicitud_reposicion_gestion x WHERE x.solicitud_id = s.id AND x.accion = 'RECHAZO')
  RETURNING 1)
SELECT 'Rechazos agregados al historial: ' || count(*) AS ajuste FROM nuevos;

-- 3. Correctivos sin movimiento (el historial es inmutable: el trigger se apaga solo en esta transaccion)
ALTER TABLE mantenimientos_equipos DISABLE TRIGGER trg_mantenimientos_equipos_inmutables;
WITH cambiados AS (
  UPDATE mantenimientos_equipos SET tipo = 'PREVENTIVO'
   WHERE observaciones LIKE '[demo]%' AND tipo = 'CORRECTIVO' AND movimiento_id IS NULL
  RETURNING 1)
SELECT 'Mantenimientos correctivos sin movimiento pasados a preventivo: ' || count(*) AS ajuste FROM cambiados;
ALTER TABLE mantenimientos_equipos ENABLE TRIGGER trg_mantenimientos_equipos_inmutables;

-- Control final: todo debe dar 0
SELECT
  (SELECT count(*) FROM incidentes i WHERE i.descripcion LIKE '[demo]%' AND i.estado = 'FINALIZADO'
      AND NOT EXISTS (SELECT 1 FROM guardias g WHERE g.enfermero_id = i.asignado_a_id
                        AND i.fecha_asignacion >= g.fecha_inicio AND i.fecha_cierre <= g.fecha_fin)) AS incidentes_fuera_de_guardia,
  (SELECT count(*) FROM solicitud_reposicion s WHERE s.estado = 'RECHAZADA' AND s.observaciones LIKE '[demo]%'
      AND NOT EXISTS (SELECT 1 FROM solicitud_reposicion_gestion x WHERE x.solicitud_id = s.id AND x.accion = 'RECHAZO')) AS rechazos_sin_historial,
  (SELECT count(*) FROM mantenimientos_equipos WHERE observaciones LIKE '[demo]%' AND tipo = 'CORRECTIVO' AND movimiento_id IS NULL) AS correctivos_sin_movimiento;

COMMIT;
