-- SOLO PARA LA BASE LOCAL sigem_dev (Docker). Nunca correr contra Supabase (producción).
-- Lo ejecuta scripts/cargar-datos-reportes-local.ps1.
--
-- 1) Limpieza: corrige inconsistencias que distorsionan los reportes.
-- 2) Carga: 90 días de actividad coherente (guardias, controles, incidentes, consumos,
--    reposiciones y mantenimientos) para que el Tablero y los informes tengan volumen.
-- Los datos cargados llevan la marca [demo-reportes]: al volver a correrlo se borran y se cargan de nuevo.

\set ON_ERROR_STOP on
BEGIN;

-- ─── 1. Limpieza ───────────────────────────────────────────────────────────────

-- Incidentes "en proceso" de enfermeros que ya no tienen guardia activa: quedaban abiertos para siempre.
UPDATE incidentes i
   SET estado = 'CANCELADO',
       motivo_cancelacion = 'Cierre administrativo: el enfermero ya no tenía una guardia activa',
       fecha_cierre = COALESCE(i.fecha_cierre, i.fecha_asignacion + interval '2 hours')
 WHERE i.estado IN ('PENDIENTE', 'EN_PROCESO')
   AND NOT EXISTS (SELECT 1 FROM guardias g WHERE g.enfermero_id = i.asignado_a_id AND g.estado = 'ACTIVA');

-- Incidentes cerrados sin fecha de cierre (los reportes de duración los descartan)
UPDATE incidentes SET fecha_cierre = fecha_asignacion + interval '1 hour'
 WHERE estado IN ('FINALIZADO', 'CANCELADO', 'RECHAZADO') AND fecha_cierre IS NULL;

-- Estados de equipos históricos → los vigentes (mismos significados)
UPDATE equipos_medicos SET estado = 'OPERATIVO'        WHERE estado = 'EN_USO';
UPDATE equipos_medicos SET estado = 'FUNCIONANDO'      WHERE estado = 'DISPONIBLE';
UPDATE equipos_medicos SET estado = 'EN_MANTENIMIENTO' WHERE estado = 'MANTENIMIENTO';
-- FUERA_DE_SERVICIO es como el servidor guarda "averiado" (no una baja): se deja como está.

-- Turnos guardados con etiquetas viejas → códigos del catálogo (TurnoGuardia)
UPDATE guardias SET turno = '7-19'  WHERE turno = 'Mañana (7-19)';
UPDATE guardias SET turno = '19-7'  WHERE turno = 'Noche (19-7)';
-- 'Tarde (14-22)' no tiene equivalente en el catálogo: se deja como está.

-- Motivos escritos de dos formas distintas (se agrupan mal en el Tablero)
UPDATE incidentes SET motivo = 'Emergencia' WHERE motivo IN ('Emergencia médica', 'Emergencia medica');

-- Planillas de stock: se archivan los insumos de prueba ("Prueba1"...) y los móviles de traslado y de
-- apoyo reciben una planilla real tomada de la de UTIM (traslado: sin medicación ni vía aérea avanzada;
-- apoyo: curación, antisépticos, descartables y kits).
UPDATE stock_estandar_movil s SET archivado = true
  FROM insumos i
 WHERE i.id = s.insumo_id AND i.nombre ILIKE 'prueba%' AND NOT s.archivado;

INSERT INTO stock_estandar_movil (tipo_movil, insumo_id, cantidad_recomendada, archivado)
SELECT destino.tipo, s.insumo_id, GREATEST(1, CEIL(s.cantidad_recomendada * destino.factor))::int, false
  FROM stock_estandar_movil s
  JOIN insumos i ON i.id = s.insumo_id AND i.activo
  CROSS JOIN (VALUES ('AMBULANCIA_TRASLADO', 0.6), ('VEHICULO_APOYO', 0.5)) AS destino(tipo, factor)
 WHERE s.tipo_movil = 'AMBULANCIA_UTIM' AND NOT s.archivado
   AND (   (destino.tipo = 'AMBULANCIA_TRASLADO' AND i.categoria NOT IN ('MEDICACION', 'VIA_AEREA'))
        OR (destino.tipo = 'VEHICULO_APOYO' AND i.categoria IN ('CURACION', 'ANTISEPTICO', 'DESCARTABLE', 'KIT')))
ON CONFLICT (tipo_movil, insumo_id) DO NOTHING;

-- Stock de cada móvil: los insumos de su planilla que no tenía se cargan completos; en traslado y
-- apoyo (que estaban vacíos) también se completan los que estaban en cero.
INSERT INTO movil_insumo (movil_id, insumo_id, cantidad_actual)
SELECT m.id, s.insumo_id, s.cantidad_recomendada
  FROM moviles m
  JOIN stock_estandar_movil s ON s.tipo_movil = m.tipo_movil AND NOT s.archivado
ON CONFLICT (movil_id, insumo_id) DO NOTHING;

UPDATE movil_insumo mi SET cantidad_actual = s.cantidad_recomendada
  FROM moviles m, stock_estandar_movil s
 WHERE m.id = mi.movil_id AND s.tipo_movil = m.tipo_movil AND s.insumo_id = mi.insumo_id
   AND NOT s.archivado AND mi.cantidad_actual = 0
   AND m.tipo_movil IN ('AMBULANCIA_TRASLADO', 'VEHICULO_APOYO');

-- Equipos médicos: números de serie con un único formato TIPO-AÑO-NÚMERO (CDF-2023-0001) y marcas
-- y modelos reales en lugar de "Marca1" / "Equipo de prueba". El cambio se replica en los controles y
-- en los historiales (que guardan copia del número), así no quedan series viejas sueltas. Los equipos
-- que ya tienen el formato nuevo no se tocan (el script se puede repetir).
CREATE TEMP TABLE equipos_renombrados AS
WITH a_renombrar AS (
  SELECT e.id, e.numero_serie AS serie_vieja, e.tipo_equipo_id,
         row_number() OVER (PARTITION BY e.tipo_equipo_id ORDER BY e.id) AS n
    FROM equipos_medicos e
   WHERE e.tipo_equipo_id IN ('CARDIODESFIBRILADOR', 'ELECTROCARDIOGRAFO', 'RESPIRADOR')
     AND e.numero_serie !~ '^(CDF|ECG|RSP)-[0-9]{4}-[0-9]{4}$'
), ya_hechos AS (
  SELECT tipo_equipo_id, count(*) AS cant FROM equipos_medicos
   WHERE numero_serie ~ '^(CDF|ECG|RSP)-[0-9]{4}-[0-9]{4}$' GROUP BY tipo_equipo_id
)
SELECT r.id, r.serie_vieja,
       CASE r.tipo_equipo_id WHEN 'CARDIODESFIBRILADOR' THEN 'CDF' WHEN 'ELECTROCARDIOGRAFO' THEN 'ECG' ELSE 'RSP' END
         || '-' || (2021 + (r.id % 5)) || '-' || lpad((COALESCE(h.cant, 0) + r.n)::text, 4, '0') AS serie_nueva,
       CASE r.tipo_equipo_id
         WHEN 'CARDIODESFIBRILADOR' THEN (ARRAY['Philips', 'ZOLL'])[1 + r.n % 2]
         WHEN 'ELECTROCARDIOGRAFO'  THEN (ARRAY['Mindray', 'GE Healthcare'])[1 + r.n % 2]
         ELSE (ARRAY['Dräger', 'Hamilton Medical'])[1 + r.n % 2] END AS marca,
       CASE r.tipo_equipo_id
         WHEN 'CARDIODESFIBRILADOR' THEN (ARRAY['HeartStart MRx', 'R Series'])[1 + r.n % 2]
         WHEN 'ELECTROCARDIOGRAFO'  THEN (ARRAY['BeneHeart R12', 'MAC 2000'])[1 + r.n % 2]
         ELSE (ARRAY['Oxylog 3000 plus', 'HAMILTON-T1'])[1 + r.n % 2] END AS modelo
  FROM a_renombrar r LEFT JOIN ya_hechos h ON h.tipo_equipo_id = r.tipo_equipo_id;

ALTER TABLE mantenimientos_equipos DISABLE TRIGGER trg_mantenimientos_equipos_inmutables;
ALTER TABLE movimientos_equipos_detalle DISABLE TRIGGER trg_movimientos_equipos_detalle_inmutables;

UPDATE equipos_medicos e SET numero_serie = r.serie_nueva, marca = r.marca, modelo = r.modelo
  FROM equipos_renombrados r WHERE r.id = e.id;
UPDATE mantenimientos_equipos m SET numero_serie_snapshot = r.serie_nueva, marca_snapshot = r.marca, modelo_snapshot = r.modelo
  FROM equipos_renombrados r WHERE r.id = m.equipo_id;
UPDATE movimientos_equipos_detalle d SET numero_serie_snapshot = r.serie_nueva, marca_snapshot = r.marca, modelo_snapshot = r.modelo
  FROM equipos_renombrados r WHERE r.id = d.equipo_id;
UPDATE control_movil_item i SET numero_serie_snapshot = r.serie_nueva
  FROM equipos_renombrados r WHERE r.id = i.equipo_medico_id;
UPDATE control_movil_item i SET numero_serie = r.serie_nueva
  FROM equipos_renombrados r WHERE i.numero_serie = r.serie_vieja;

ALTER TABLE mantenimientos_equipos ENABLE TRIGGER trg_mantenimientos_equipos_inmutables;
ALTER TABLE movimientos_equipos_detalle ENABLE TRIGGER trg_movimientos_equipos_detalle_inmutables;

-- ─── 2. Borrar la carga anterior (marca [demo-reportes]) ──────────────────────
CREATE TEMP TABLE demo_guardias AS
  SELECT DISTINCT guardia_id AS id FROM control_movil WHERE observaciones LIKE '[demo-reportes]%';
DELETE FROM consumo_insumo WHERE incidente_id IN (SELECT id FROM incidentes WHERE descripcion LIKE '[demo-reportes]%');
DELETE FROM incidente_historial_asignacion WHERE incidente_id IN (SELECT id FROM incidentes WHERE descripcion LIKE '[demo-reportes]%');
DELETE FROM notificaciones WHERE incidente_id IN (SELECT id FROM incidentes WHERE descripcion LIKE '[demo-reportes]%');
DELETE FROM incidentes WHERE descripcion LIKE '[demo-reportes]%';
DELETE FROM solicitud_reposicion_item WHERE solicitud_id IN (SELECT id FROM solicitud_reposicion WHERE observaciones LIKE '[demo-reportes]%');
DELETE FROM solicitud_reposicion WHERE observaciones LIKE '[demo-reportes]%';
DELETE FROM control_movil_item WHERE control_id IN (SELECT id FROM control_movil WHERE observaciones LIKE '[demo-reportes]%');
DELETE FROM control_movil WHERE observaciones LIKE '[demo-reportes]%';
DELETE FROM guardias WHERE id IN (SELECT id FROM demo_guardias);
-- Los mantenimientos no se borran: el historial de equipos es inmutable (trigger). Se cargan una sola vez.

-- ─── 3. Carga de 90 días de actividad ─────────────────────────────────────────

DO $$
DECLARE
  enfermeros bigint[] := ARRAY(SELECT id FROM usuarios WHERE rol = 'ENF' AND activo ORDER BY id);
  despachadores bigint[] := ARRAY(SELECT id FROM usuarios WHERE rol = 'DES' AND activo ORDER BY id);
  coordinadores bigint[] := ARRAY(SELECT id FROM usuarios WHERE rol = 'JEF' AND activo ORDER BY id);
  moviles_ids bigint[] := ARRAY(SELECT id FROM moviles ORDER BY id);
  motivos text[] := ARRAY['Emergencia','Emergencia','Emergencia','Dolor de pecho','Traumatismo','Traumatismo',
                          'Desvanecimiento','Intoxicación','Control clínico','Control clínico','Reacción alérgica',
                          'Asfixia','Glucemia alterada','Psiquiátrico','Herida cortopunzante','Traslado programado'];
  calles text[] := ARRAY['Av. Colón 1200','Bv. San Juan 450','Av. Vélez Sarsfield 2100','Obispo Trejo 340',
                         'Av. Sabattini 3800','Rondeau 780','Av. Fuerza Aérea 2900','Duarte Quirós 1550',
                         'Av. Rafael Núñez 4500','La Rioja 900','Av. Circunvalación km 8','Caseros 1220'];
  nombres text[] := ARRAY['María López','Jorge Díaz','Ana Torres','Luis Romero','Carla Suárez','Pedro Molina',
                          'Sofía Herrera','Diego Castro','Lucía Ríos','Martín Ortiz','Paula Giménez','Raúl Medina'];
  dia int; turno_slot int; g_id bigint; enf bigint; mov bigint; tipo_mov text;
  inicio timestamp; fin timestamp; n_inc int; k int; inc_id bigint; asig timestamp; llegada timestamp;
  cierre timestamp; prioridad text; numero bigint; cancelado boolean; ctrl_id bigint; novedad boolean;
  sol_id bigint; r double precision; estado_sol text; turno text;
BEGIN
  IF array_length(enfermeros, 1) IS NULL OR array_length(moviles_ids, 1) IS NULL OR array_length(despachadores, 1) IS NULL
     OR array_length(coordinadores, 1) IS NULL THEN
    RAISE EXCEPTION 'Faltan enfermeros, despachadores, coordinadores o móviles: corré antes seed-local-demo.ps1';
  END IF;

  PERFORM setseed(0.42);
  SELECT COALESCE(MAX(numero_incidente), 0) INTO numero FROM incidentes;

  FOR dia IN REVERSE 90..1 LOOP
    FOR turno_slot IN 0..2 LOOP
      enf := enfermeros[1 + ((dia * 3 + turno_slot) % array_length(enfermeros, 1))];
      mov := moviles_ids[1 + ((dia + turno_slot * 2) % array_length(moviles_ids, 1))];
      SELECT tipo_movil INTO tipo_mov FROM moviles WHERE id = mov;
      -- 7-19 y 8-20 de día, 19-7 de noche (horarios de Argentina guardados en UTC: +3 h)
      turno := CASE turno_slot WHEN 0 THEN '7-19' WHEN 1 THEN '8-20' ELSE '19-7' END;
      inicio := date_trunc('day', (now() AT TIME ZONE 'UTC') - make_interval(days => dia))
                + CASE turno_slot WHEN 0 THEN interval '10 hours' WHEN 1 THEN interval '11 hours' ELSE interval '22 hours' END;
      fin := inicio + interval '12 hours';
      IF fin > (now() AT TIME ZONE 'UTC') THEN CONTINUE; END IF;
      -- Sin superponerse con otra guardia del mismo enfermero ni del mismo móvil
      IF EXISTS (SELECT 1 FROM guardias x
                  WHERE (x.enfermero_id = enf OR x.movil_id = mov)
                    AND x.fecha_inicio < fin
                    AND COALESCE(x.fecha_fin, now() AT TIME ZONE 'UTC') > inicio) THEN
        CONTINUE;
      END IF;

      INSERT INTO guardias (enfermero_id, movil_id, tipo_guardia, turno, fecha_inicio, fecha_fin, estado,
                            fecha_fin_programada, turno_excedido, cierre_automatico)
      VALUES (enf, mov, 'MOVIL', turno, inicio, fin, 'FINALIZADA', fin, false, random() < 0.6)
      RETURNING id INTO g_id;

      -- Control del móvil al empezar la guardia (plantilla del tipo de móvil)
      novedad := random() < 0.25;
      INSERT INTO control_movil (movil_id, guardia_id, enfermero_id, fecha, resultado, observaciones,
                                 total_faltantes, total_equipos_con_novedad, total_discrepancias_sistema)
      VALUES (mov, g_id, enf, inicio + interval '15 minutes', CASE WHEN novedad THEN 'CON_NOVEDADES' ELSE 'CONFORME' END,
              CASE WHEN novedad THEN '[demo-reportes] Faltantes informados al coordinador' ELSE '[demo-reportes]' END, 0, 0, 0)
      RETURNING id INTO ctrl_id;
      INSERT INTO control_movil_item (control_id, insumo_id, cantidad_recomendada, cantidad_sistema, cantidad_contada, equipo_no_coincide)
      SELECT ctrl_id, s.insumo_id, s.cantidad_recomendada, s.cantidad_recomendada,
             CASE WHEN novedad AND random() < 0.08 THEN GREATEST(s.cantidad_recomendada - 1 - floor(random() * 2)::int, 0)
                  ELSE s.cantidad_recomendada END,
             false
        FROM stock_estandar_movil s WHERE s.tipo_movil = tipo_mov AND NOT s.archivado;
      UPDATE control_movil c SET total_faltantes = (SELECT count(*) FROM control_movil_item i
                                                     WHERE i.control_id = c.id AND i.cantidad_contada < i.cantidad_recomendada)
       WHERE c.id = ctrl_id;
      UPDATE control_movil SET resultado = 'CONFORME' WHERE id = ctrl_id AND total_faltantes = 0;

      -- Incidentes de la guardia (más los fines de semana)
      n_inc := floor(random() * (CASE WHEN extract(isodow FROM inicio) >= 6 THEN 4 ELSE 3 END))::int;
      FOR k IN 1..n_inc LOOP
        numero := numero + 1;
        r := random();
        prioridad := CASE WHEN r < 0.30 THEN 'ALTA' WHEN r < 0.70 THEN 'MEDIA' ELSE 'BAJA' END;
        asig := inicio + make_interval(mins => 30 + floor(random() * 600)::int);
        llegada := asig + make_interval(mins => CASE prioridad WHEN 'ALTA' THEN 6 WHEN 'MEDIA' THEN 12 ELSE 20 END
                                                 + floor(random() * 12)::int);
        cierre := llegada + make_interval(mins => 25 + floor(random() * 80)::int);
        cancelado := random() < 0.08;

        INSERT INTO incidentes (titulo, descripcion, ubicacion, motivo, paciente_nombre, paciente_dni, prioridad,
                                numero_incidente, asignado_a_id, creado_por_id, movil_id, fecha_asignacion,
                                fecha_cierre, fecha_llegada_lugar, motivo_cancelacion, estado)
        VALUES ('Atención ' || lower(motivos[1 + floor(random() * array_length(motivos, 1))::int]),
                '[demo-reportes] Incidente de prueba generado para los reportes',
                calles[1 + floor(random() * array_length(calles, 1))::int],
                motivos[1 + floor(random() * array_length(motivos, 1))::int],
                nombres[1 + floor(random() * array_length(nombres, 1))::int],
                (20000000 + floor(random() * 25000000)::int)::text,
                prioridad, numero,
                CASE WHEN cancelado THEN NULL ELSE enf END,
                despachadores[1 + floor(random() * array_length(despachadores, 1))::int],
                CASE WHEN cancelado THEN NULL ELSE mov END,
                asig,
                CASE WHEN cancelado THEN asig + interval '20 minutes' ELSE cierre END,
                CASE WHEN cancelado THEN NULL ELSE llegada END,
                CASE WHEN cancelado THEN 'El paciente se trasladó por sus medios' END,
                CASE WHEN cancelado THEN 'CANCELADO' ELSE 'FINALIZADO' END)
        RETURNING id INTO inc_id;

        IF cancelado THEN
          INSERT INTO incidente_historial_asignacion (incidente_id, enfermero_id, movil_id, tipo, motivo, fecha)
          VALUES (inc_id, enf, mov, 'CANCELACION', 'El paciente se trasladó por sus medios', asig + interval '20 minutes');
        ELSE
          -- Insumos usados en la atención
          INSERT INTO consumo_insumo (movil_id, insumo_id, cantidad, observaciones, enfermero_id, incidente_id, lote_id, fecha)
          SELECT mov, s.insumo_id, 1 + floor(random() * 3)::int, '[demo-reportes]', enf, inc_id,
                 gen_random_uuid()::text, llegada + interval '10 minutes'
            FROM stock_estandar_movil s
           WHERE s.tipo_movil = tipo_mov AND NOT s.archivado
           ORDER BY random() LIMIT 1 + floor(random() * 2)::int;
        END IF;
      END LOOP;

      -- Pedido de reposición del móvil (uno cada tres guardias, aprox.)
      IF random() < 0.33 THEN
        r := random();
        estado_sol := CASE WHEN r < 0.72 THEN 'COMPLETADA' WHEN r < 0.88 THEN 'PARCIAL' ELSE 'RECHAZADA' END;
        INSERT INTO solicitud_reposicion (movil_id, enfermero_id, fecha, estado, observaciones, motivo_resolucion,
                                          usuario_ultima_gestion_id, fecha_ultima_gestion, prioridad, es_interna,
                                          guardia_id, archivado, archivado_enfermero)
        VALUES (mov, enf, fin - interval '2 hours', estado_sol, '[demo-reportes] Reposición al cierre de la guardia',
                CASE WHEN estado_sol = 'RECHAZADA' THEN 'Sin stock en el depósito central' END,
                coordinadores[1 + floor(random() * array_length(coordinadores, 1))::int],
                fin + make_interval(mins => 30 + floor(random() * 300)::int),
                CASE WHEN random() < 0.2 THEN 'URGENTE' ELSE 'NORMAL' END, false, g_id, false, false)
        RETURNING id INTO sol_id;
        INSERT INTO solicitud_reposicion_item (solicitud_id, insumo_id, cantidad_solicitada, cantidad_entregada, cantidad_actual_al_momento)
        SELECT sol_id, x.insumo_id, x.pedida,
               CASE estado_sol WHEN 'COMPLETADA' THEN x.pedida WHEN 'PARCIAL' THEN GREATEST(x.pedida / 2, 1) ELSE 0 END,
               GREATEST(x.cantidad_recomendada - x.pedida, 0)
          FROM (SELECT s.insumo_id, s.cantidad_recomendada, 1 + floor(random() * 5)::int AS pedida
                  FROM stock_estandar_movil s
                 WHERE s.tipo_movil = tipo_mov AND NOT s.archivado
                 ORDER BY random() LIMIT 2 + floor(random() * 3)::int) x;
      END IF;
    END LOOP;
  END LOOP;

  -- Mantenimiento preventivo de los equipos que no están dados de baja (uno o dos en el período)
  INSERT INTO mantenimientos_equipos (equipo_id, tipo, fecha_realizacion, responsable_id, observaciones,
                                      tipo_equipo_snapshot, numero_serie_snapshot, marca_snapshot, modelo_snapshot)
  SELECT e.id, CASE WHEN random() < 0.8 THEN 'PREVENTIVO' ELSE 'CORRECTIVO' END,
         (current_date - (5 + floor(random() * 80)::int)),
         coordinadores[1 + floor(random() * array_length(coordinadores, 1))::int],
         '[demo-reportes] Revisión periódica', e.tipo_equipo_id, e.numero_serie, e.marca, e.modelo
    FROM equipos_medicos e, generate_series(1, 2) AS vez
   WHERE e.estado <> 'BAJA' AND e.tipo_equipo_id IS NOT NULL AND (vez = 1 OR random() < 0.4)
     AND NOT EXISTS (SELECT 1 FROM mantenimientos_equipos m WHERE m.observaciones LIKE '[demo-reportes]%');

  RAISE NOTICE 'Carga [demo-reportes] terminada.';
END $$;

COMMIT;

-- Resumen
SELECT 'guardias' AS tabla, count(*) FROM guardias
UNION ALL SELECT 'incidentes', count(*) FROM incidentes
UNION ALL SELECT 'controles', count(*) FROM control_movil
UNION ALL SELECT 'consumos', count(*) FROM consumo_insumo
UNION ALL SELECT 'reposiciones', count(*) FROM solicitud_reposicion
UNION ALL SELECT 'mantenimientos', count(*) FROM mantenimientos_equipos;
