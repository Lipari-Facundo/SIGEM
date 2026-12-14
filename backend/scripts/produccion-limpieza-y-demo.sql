-- LIMPIEZA Y CARGA DE DEMOSTRACION PARA PRODUCCION (Supabase). Lo ejecuta aplicar-limpieza-produccion.ps1
-- (tambien sirve para ensayarlo sobre una copia local). Corre en UNA transaccion: si algo falla, no cambia nada.
-- ANTES: backup con backup-supabase.ps1.
--
--  1. Conserva solo: admin y las cuentas lara@gmail.com, pammluna00@gmail.com y benjac20100@gmail.com.
--  2. Borra la actividad (incidentes, guardias, controles, consumos, reposiciones, notificaciones) y los
--     demas usuarios. El historial de equipos y del deposito se conserva, reasignado a usuarios vigentes.
--  3. Corrige los catalogos: planillas de prueba archivadas, planillas reales de traslado y apoyo, stock completo.
--  4. Crea usuarios de demostracion @sigem.com de todos los roles (contrasena Demo1234).
--  5. Carga 180 dias de actividad coherente para los reportes (marca [demo]).
--    Limite conocido: no descuenta stock del deposito ni de los moviles (las cantidades quedan en la planilla).

\set ON_ERROR_STOP on
BEGIN;
-- Supabase corta las sentencias largas: se da margen solo dentro de esta transaccion
SET LOCAL statement_timeout = '15min';

-- ─── 1. Cuentas que se conservan ──────────────────────────────────────────────
CREATE TEMP TABLE conservar ON COMMIT DROP AS
SELECT id, username, rol FROM usuarios
 WHERE username = 'admin'
    OR lower(email) IN ('lara@gmail.com', 'pammluna00@gmail.com', 'benjac20100@gmail.com');

DO $$
BEGIN
  IF (SELECT count(*) FROM conservar) <> 4 THEN
    RAISE EXCEPTION 'Se esperaban 4 cuentas a conservar (admin + 3 mails) y se encontraron %. No se cambia nada.',
      (SELECT count(*) FROM conservar);
  END IF;
  IF (SELECT rol FROM usuarios WHERE lower(email) = 'lara@gmail.com') <> 'JEF' THEN
    RAISE EXCEPTION 'lara@gmail.com debe ser coordinadora (JEF): se usa como responsable del historial de equipos.';
  END IF;
END $$;
SELECT 'Se conserva: ' || username || ' (' || rol || ')' AS cuentas FROM conservar ORDER BY rol;

-- ─── 2. Usuarios de demostracion (@sigem.com, contrasena Demo1234) ─────────────
-- Se crean antes de borrar a los demas, para reasignarles el historial de equipos.
CREATE TEMP TABLE demo_usuarios (username text, nombre text, apellido text, rol text, dni text) ON COMMIT DROP;
INSERT INTO demo_usuarios VALUES
  ('mtorres',    'Martina',   'Torres',    'ENF', '41000001'),
  ('nherrera',   'Nicolás',   'Herrera',   'ENF', '41000002'),
  ('vrios',      'Valentina', 'Ríos',      'ENF', '41000003'),
  ('smolina',    'Santiago',  'Molina',    'ENF', '41000004'),
  ('csuarez',    'Camila',    'Suárez',    'ENF', '41000005'),
  ('tromero',    'Tomás',     'Romero',    'ENF', '41000006'),
  ('fcastro',    'Florencia', 'Castro',    'ENF', '41000007'),
  ('jortiz',     'Joaquín',   'Ortiz',     'ENF', '41000008'),
  ('agimenez',   'Agustina',  'Giménez',   'ENF', '41000009'),
  ('lmedina',    'Lucas',     'Medina',    'ENF', '41000010'),
  ('pdominguez', 'Paula',     'Domínguez', 'DES', '41000011'),
  ('facosta',    'Federico',  'Acosta',    'DES', '41000012'),
  ('cvega',      'Carolina',  'Vega',      'DES', '41000013'),
  ('mferreyra',  'Matías',    'Ferreyra',  'DES', '41000014'),
  ('gperalta',   'Gabriela',  'Peralta',   'JEF', '41000015'),
  ('rsosa',      'Ricardo',   'Sosa',      'JEF', '41000016'),
  ('nquiroga',   'Natalia',   'Quiroga',   'JEF', '41000017'),
  ('hpaz',       'Hernán',    'Paz',       'DIR', '41000018'),
  ('sledesma',   'Silvina',   'Ledesma',   'DIR', '41000019');

-- Libera usuario, mail o DNI si los tenia una cuenta vieja que se va a borrar
UPDATE usuarios u SET username = 'borrar_' || u.id, email = 'borrar_' || u.id || '@borrar.local', dni = NULL
 WHERE u.id NOT IN (SELECT id FROM conservar)
   AND (u.username IN (SELECT username FROM demo_usuarios)
        OR lower(u.email) IN (SELECT username || '@sigem.com' FROM demo_usuarios)
        OR u.dni IN (SELECT dni FROM demo_usuarios));

DO $$
BEGIN
  -- Nunca pisar una cuenta real con un usuario demo
  IF EXISTS (SELECT 1 FROM conservar c JOIN demo_usuarios d ON d.username = c.username) THEN
    RAISE EXCEPTION 'Una cuenta que se conserva tiene el mismo usuario que un usuario demo. No se cambia nada.';
  END IF;
END $$;

INSERT INTO usuarios (username, password, nombre, apellido, dni, email, telefono, fecha_nacimiento, domicilio,
                      rol, disponible, activo, intentos_fallidos, debe_cambiar_password)
SELECT d.username, '$2a$10$lKa2GTWeOOVl60xhlM.sXu0tMV9aScvz6MUGeAaGKbic9RS.cIxaK', d.nombre, d.apellido, d.dni,
       d.username || '@sigem.com', '351' || lpad((4000000 + row_number() OVER (ORDER BY d.dni))::text, 7, '0'),
       date '1980-01-01' + ((row_number() OVER (ORDER BY d.dni)) * 397)::int,
       'Av. Colón ' || (100 * row_number() OVER (ORDER BY d.dni)) || ', Córdoba',
       d.rol, true, true, 0, false
  FROM demo_usuarios d
ON CONFLICT (username) DO UPDATE
   SET password = EXCLUDED.password, activo = true, disponible = true, intentos_fallidos = 0,
       bloqueado_hasta = NULL, debe_cambiar_password = false;

CREATE TEMP TABLE vigentes ON COMMIT DROP AS
SELECT id FROM conservar UNION SELECT u.id FROM usuarios u JOIN demo_usuarios d ON d.username = u.username;

-- ─── 3. Borrar la actividad ───────────────────────────────────────────────────
DELETE FROM notificaciones;
DELETE FROM consumo_insumo;
DELETE FROM incidente_historial_asignacion;
DELETE FROM incidentes;
DELETE FROM control_movil_item;
DELETE FROM control_movil;
DELETE FROM movimiento_deposito_central WHERE solicitud_id IS NOT NULL;
DELETE FROM solicitud_reposicion_gestion;
DELETE FROM solicitud_reposicion_item;
DELETE FROM solicitud_reposicion;
DELETE FROM guardias;
DELETE FROM tokens_recuperacion WHERE usuario_id NOT IN (SELECT id FROM vigentes);

-- ─── 4. Historial de equipos y deposito: se conserva, reasignado ──────────────
-- Coordinadora de referencia: lara@gmail.com; enfermera de referencia: la primera demo.
CREATE TEMP TABLE referencia ON COMMIT DROP AS
SELECT (SELECT id FROM usuarios WHERE lower(email) = 'lara@gmail.com') AS jef,
       (SELECT nombre || ' ' || apellido FROM usuarios WHERE lower(email) = 'lara@gmail.com') AS jef_nombre,
       (SELECT id FROM usuarios WHERE username = 'mtorres') AS enf,
       'Martina Torres'::text AS enf_nombre;

ALTER TABLE mantenimientos_equipos DISABLE TRIGGER trg_mantenimientos_equipos_inmutables;
ALTER TABLE movimientos_equipos DISABLE TRIGGER trg_movimientos_equipos_inmutables;

UPDATE mantenimientos_equipos SET actor_id = r.jef, actor_nombre_snapshot = r.jef_nombre
  FROM referencia r WHERE actor_id IS NOT NULL AND actor_id NOT IN (SELECT id FROM vigentes);
UPDATE mantenimientos_equipos SET responsable_id = r.enf, responsable_nombre_snapshot = r.enf_nombre
  FROM referencia r WHERE responsable_id NOT IN (SELECT id FROM vigentes);
UPDATE movimientos_equipos SET actor_id = r.jef
  FROM referencia r WHERE actor_id IS NOT NULL AND actor_id NOT IN (SELECT id FROM vigentes);
UPDATE movimientos_equipos SET responsable_id = r.enf
  FROM referencia r WHERE responsable_id IS NOT NULL AND responsable_id NOT IN (SELECT id FROM vigentes);

ALTER TABLE mantenimientos_equipos ENABLE TRIGGER trg_mantenimientos_equipos_inmutables;
ALTER TABLE movimientos_equipos ENABLE TRIGGER trg_movimientos_equipos_inmutables;

UPDATE asignaciones_equipos SET coordinador_id = r.jef
  FROM referencia r WHERE coordinador_id NOT IN (SELECT id FROM vigentes);
UPDATE movimiento_deposito_central SET usuario_id = r.jef
  FROM referencia r WHERE usuario_id IS NOT NULL AND usuario_id NOT IN (SELECT id FROM vigentes);

-- ─── 5. Borrar las demas cuentas ──────────────────────────────────────────────
DELETE FROM tokens_recuperacion WHERE usuario_id NOT IN (SELECT id FROM vigentes);
DELETE FROM usuarios WHERE id NOT IN (SELECT id FROM vigentes);

-- ─── 6. Catalogos: planillas y stock de los moviles ──────────────────────────
UPDATE stock_estandar_movil s SET archivado = true
  FROM insumos i WHERE i.id = s.insumo_id AND i.nombre ILIKE 'prueba%' AND NOT s.archivado;

INSERT INTO stock_estandar_movil (tipo_movil, insumo_id, cantidad_recomendada, archivado)
SELECT destino.tipo, s.insumo_id, GREATEST(1, CEIL(s.cantidad_recomendada * destino.factor))::int, false
  FROM stock_estandar_movil s
  JOIN insumos i ON i.id = s.insumo_id AND i.activo
  CROSS JOIN (VALUES ('AMBULANCIA_TRASLADO', 0.6), ('VEHICULO_APOYO', 0.5)) AS destino(tipo, factor)
 WHERE s.tipo_movil = 'AMBULANCIA_UTIM' AND NOT s.archivado
   AND (   (destino.tipo = 'AMBULANCIA_TRASLADO' AND i.categoria NOT IN ('MEDICACION', 'VIA_AEREA'))
        OR (destino.tipo = 'VEHICULO_APOYO' AND i.categoria IN ('CURACION', 'ANTISEPTICO', 'DESCARTABLE', 'KIT')))
ON CONFLICT (tipo_movil, insumo_id) DO NOTHING;

INSERT INTO movil_insumo (movil_id, insumo_id, cantidad_actual)
SELECT m.id, s.insumo_id, s.cantidad_recomendada
  FROM moviles m JOIN stock_estandar_movil s ON s.tipo_movil = m.tipo_movil AND NOT s.archivado
ON CONFLICT (movil_id, insumo_id) DO NOTHING;

-- Con la actividad borrada, todos los moviles arrancan con la planilla completa
UPDATE movil_insumo mi SET cantidad_actual = s.cantidad_recomendada
  FROM moviles m, stock_estandar_movil s
 WHERE m.id = mi.movil_id AND s.tipo_movil = m.tipo_movil AND s.insumo_id = mi.insumo_id
   AND NOT s.archivado AND mi.cantidad_actual < s.cantidad_recomendada;

-- ─── 7. 180 dias de actividad ────────────────────────────────────────────────
DO $$
DECLARE
  enfermeros bigint[] := ARRAY(SELECT u.id FROM usuarios u JOIN demo_usuarios d ON d.username = u.username WHERE d.rol = 'ENF' ORDER BY u.id);
  despachadores bigint[] := ARRAY(SELECT u.id FROM usuarios u JOIN demo_usuarios d ON d.username = u.username WHERE d.rol = 'DES' ORDER BY u.id);
  coordinadores bigint[] := ARRAY(SELECT id FROM usuarios WHERE rol = 'JEF' AND activo ORDER BY id);
  moviles_ids bigint[] := ARRAY(SELECT id FROM moviles ORDER BY id);
  motivos text[] := ARRAY['Emergencia','Emergencia','Emergencia','Dolor de pecho','Dolor de pecho','Traumatismo',
                          'Traumatismo','Desvanecimiento','Intoxicación','Control clínico','Control clínico',
                          'Reacción alérgica','Asfixia','Glucemia alterada','Psiquiátrico','Herida cortopunzante',
                          'Traslado programado','Caída de altura','Convulsiones','Quemadura'];
  calles text[] := ARRAY['Av. Colón 1200','Bv. San Juan 450','Av. Vélez Sarsfield 2100','Obispo Trejo 340',
                         'Av. Sabattini 3800','Rondeau 780','Av. Fuerza Aérea 2900','Duarte Quirós 1550',
                         'Av. Rafael Núñez 4500','La Rioja 900','Av. Circunvalación km 8','Caseros 1220',
                         'Av. Maipú 650','Bv. Chacabuco 1100','Av. Monseñor Pablo Cabrera 3300','Belgrano 420'];
  nombres text[] := ARRAY['María López','Jorge Díaz','Ana Torres','Luis Romero','Carla Suárez','Pedro Molina',
                          'Sofía Herrera','Diego Castro','Lucía Ríos','Martín Ortiz','Paula Giménez','Raúl Medina',
                          'Elena Vázquez','Hugo Benítez','Rosa Cabrera','Oscar Funes','Julia Paredes','Iván Godoy'];
  dia int; slot int; g_id bigint; enf bigint; mov bigint; tipo_mov text; turno text;
  inicio timestamp; fin timestamp; ahora timestamp := now() AT TIME ZONE 'UTC';
  n_inc int; k int; inc_id bigint; asig timestamp; llegada timestamp; cierre timestamp; prioridad text;
  numero bigint := 0; cancelado boolean; ctrl_id bigint; novedad boolean; sol_id bigint; r double precision;
  estado_sol text; jef bigint; des bigint;
BEGIN
  PERFORM setseed(0.42);

  FOR dia IN REVERSE 180..1 LOOP
    -- Guardia central del coordinador (7 a 19)
    jef := coordinadores[1 + (dia % array_length(coordinadores, 1))];
    inicio := date_trunc('day', ahora - make_interval(days => dia)) + interval '10 hours';
    INSERT INTO guardias (enfermero_id, movil_id, tipo_guardia, turno, fecha_inicio, fecha_fin, estado,
                          fecha_fin_programada, turno_excedido, cierre_automatico)
    VALUES (jef, NULL, 'CENTRAL', '7-19', inicio, inicio + interval '12 hours', 'FINALIZADA',
            inicio + interval '12 hours', false, random() < 0.5);

    -- Pedido interno del coordinador al deposito (dia por medio)
    IF dia % 2 = 0 THEN
      r := random();
      estado_sol := CASE WHEN dia <= 4 AND r < 0.5 THEN 'PENDIENTE' WHEN r < 0.70 THEN 'COMPLETADA'
                         WHEN r < 0.85 THEN 'PARCIAL' ELSE 'RECHAZADA' END;
      INSERT INTO solicitud_reposicion (movil_id, enfermero_id, fecha, estado, observaciones, motivo_resolucion,
                                        usuario_ultima_gestion_id, fecha_ultima_gestion, prioridad, es_interna,
                                        guardia_id, archivado, archivado_enfermero)
      VALUES (NULL, jef, inicio + interval '2 hours', estado_sol, '[demo] Pedido interno del área de enfermería',
              CASE WHEN estado_sol = 'RECHAZADA' THEN 'Sin stock en el depósito central' END,
              CASE WHEN estado_sol = 'PENDIENTE' THEN NULL ELSE coordinadores[1 + ((dia + 1) % array_length(coordinadores, 1))] END,
              CASE WHEN estado_sol = 'PENDIENTE' THEN NULL ELSE inicio + interval '6 hours' END,
              (ARRAY['NORMAL','NORMAL','URGENTE','PROGRAMADA'])[1 + floor(random() * 4)::int], true, NULL, dia > 60, false)
      RETURNING id INTO sol_id;
      INSERT INTO solicitud_reposicion_item (solicitud_id, insumo_id, cantidad_solicitada, cantidad_entregada, cantidad_actual_al_momento)
      SELECT sol_id, x.id, x.pedida,
             CASE estado_sol WHEN 'COMPLETADA' THEN x.pedida WHEN 'PARCIAL' THEN GREATEST(x.pedida / 2, 1) ELSE 0 END, 0
        FROM (SELECT i.id, 2 + floor(random() * 8)::int AS pedida FROM insumos i
               WHERE i.activo AND i.nombre NOT ILIKE 'prueba%' AND i.tipo = 'CONSUMIBLE'
               ORDER BY random() LIMIT 2 + floor(random() * 4)::int) x;
      IF estado_sol IN ('COMPLETADA', 'PARCIAL') THEN
        INSERT INTO solicitud_reposicion_gestion (solicitud_id, coordinador_id, accion, detalle, observaciones, fecha)
        SELECT sol_id, coordinadores[1 + ((dia + 1) % array_length(coordinadores, 1))], 'ENTREGA',
               string_agg(i.nombre || ': ' || it.cantidad_entregada, ', '), NULL, inicio + interval '6 hours'
          FROM solicitud_reposicion_item it JOIN insumos i ON i.id = it.insumo_id WHERE it.solicitud_id = sol_id;
      END IF;
      IF estado_sol = 'RECHAZADA' THEN
        INSERT INTO solicitud_reposicion_gestion (solicitud_id, coordinador_id, accion, detalle, observaciones, fecha)
        VALUES (sol_id, coordinadores[1 + ((dia + 1) % array_length(coordinadores, 1))], 'RECHAZO', 'Solicitud rechazada',
                'Sin stock en el depósito central', inicio + interval '6 hours');
      END IF;
    END IF;

    FOR slot IN 0..2 LOOP
      enf := enfermeros[1 + ((dia * 3 + slot) % array_length(enfermeros, 1))];
      mov := moviles_ids[1 + ((dia + slot * 2) % array_length(moviles_ids, 1))];
      SELECT tipo_movil INTO tipo_mov FROM moviles WHERE id = mov;
      turno := CASE slot WHEN 0 THEN '7-19' WHEN 1 THEN '8-20' ELSE '19-7' END;
      inicio := date_trunc('day', ahora - make_interval(days => dia))
                + CASE slot WHEN 0 THEN interval '10 hours' WHEN 1 THEN interval '11 hours' ELSE interval '22 hours' END;
      fin := inicio + interval '12 hours';
      IF fin > ahora THEN CONTINUE; END IF;
      IF EXISTS (SELECT 1 FROM guardias x WHERE (x.enfermero_id = enf OR x.movil_id = mov)
                    AND x.fecha_inicio < fin AND COALESCE(x.fecha_fin, ahora) > inicio) THEN
        CONTINUE;
      END IF;

      INSERT INTO guardias (enfermero_id, movil_id, tipo_guardia, turno, fecha_inicio, fecha_fin, estado,
                            fecha_fin_programada, turno_excedido, cierre_automatico)
      VALUES (enf, mov, 'MOVIL', turno, inicio, fin, 'FINALIZADA', fin, false, random() < 0.6)
      RETURNING id INTO g_id;

      -- Control del movil al empezar la guardia
      novedad := random() < 0.25;
      INSERT INTO control_movil (movil_id, guardia_id, enfermero_id, fecha, resultado, observaciones,
                                 total_faltantes, total_equipos_con_novedad, total_discrepancias_sistema)
      VALUES (mov, g_id, enf, inicio + interval '15 minutes', 'CONFORME',
              CASE WHEN novedad THEN '[demo] Faltantes informados al coordinador' ELSE '[demo]' END, 0, 0, 0)
      RETURNING id INTO ctrl_id;
      INSERT INTO control_movil_item (control_id, insumo_id, cantidad_recomendada, cantidad_sistema, cantidad_contada, equipo_no_coincide)
      SELECT ctrl_id, s.insumo_id, s.cantidad_recomendada, s.cantidad_recomendada,
             CASE WHEN novedad AND random() < 0.08 THEN GREATEST(s.cantidad_recomendada - 1 - floor(random() * 2)::int, 0)
                  ELSE s.cantidad_recomendada END, false
        FROM stock_estandar_movil s WHERE s.tipo_movil = tipo_mov AND NOT s.archivado;
      UPDATE control_movil c SET total_faltantes = (SELECT count(*) FROM control_movil_item i
                                                     WHERE i.control_id = c.id AND i.cantidad_contada < i.cantidad_recomendada)
       WHERE c.id = ctrl_id;
      UPDATE control_movil SET resultado = 'CON_NOVEDADES' WHERE id = ctrl_id AND total_faltantes > 0;

      -- Incidentes de la guardia (mas los fines de semana)
      n_inc := 1 + floor(random() * (CASE WHEN extract(isodow FROM inicio) >= 6 THEN 4 ELSE 3 END))::int;
      FOR k IN 1..n_inc LOOP
        numero := numero + 1;
        r := random();
        prioridad := CASE WHEN r < 0.30 THEN 'ALTA' WHEN r < 0.70 THEN 'MEDIA' ELSE 'BAJA' END;
        -- Asignacion, llegada y cierre siempre dentro de la guardia (12 h)
        asig := inicio + make_interval(mins => 30 + floor(random() * 540)::int);
        llegada := asig + make_interval(mins => CASE prioridad WHEN 'ALTA' THEN 6 WHEN 'MEDIA' THEN 12 ELSE 20 END
                                                 + floor(random() * 12)::int);
        cierre := llegada + make_interval(mins => 25 + floor(random() * 80)::int);
        cancelado := random() < 0.07;
        des := despachadores[1 + floor(random() * array_length(despachadores, 1))::int];

        INSERT INTO incidentes (titulo, descripcion, ubicacion, motivo, paciente_nombre, paciente_dni, prioridad,
                                numero_incidente, asignado_a_id, creado_por_id, movil_id, fecha_asignacion,
                                fecha_cierre, fecha_llegada_lugar, motivo_cancelacion, estado)
        VALUES ('Atención ' || lower(motivos[1 + floor(random() * array_length(motivos, 1))::int]),
                '[demo] Incidente de demostración para los reportes',
                calles[1 + floor(random() * array_length(calles, 1))::int],
                motivos[1 + floor(random() * array_length(motivos, 1))::int],
                nombres[1 + floor(random() * array_length(nombres, 1))::int],
                (20000000 + floor(random() * 25000000)::int)::text,
                prioridad, numero,
                CASE WHEN cancelado THEN NULL ELSE enf END, des, CASE WHEN cancelado THEN NULL ELSE mov END,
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
          INSERT INTO consumo_insumo (movil_id, insumo_id, cantidad, observaciones, enfermero_id, incidente_id, lote_id, fecha)
          SELECT mov, s.insumo_id, 1 + floor(random() * 3)::int, '[demo]', enf, inc_id, gen_random_uuid()::text,
                 llegada + interval '10 minutes'
            FROM stock_estandar_movil s JOIN insumos i ON i.id = s.insumo_id
           WHERE s.tipo_movil = tipo_mov AND NOT s.archivado AND i.tipo = 'CONSUMIBLE'
           ORDER BY random() LIMIT 1 + floor(random() * 3)::int;
        END IF;
        IF dia <= 14 THEN
          INSERT INTO notificaciones (usuario_id, incidente_id, mensaje, leida, fecha_creacion, tipo, compartida)
          VALUES (enf, inc_id, 'Nuevo incidente asignado: ' || prioridad || ' en la guardia', dia > 2, asig,
                  'INCIDENTE_ASIGNADO', false);
        END IF;
      END LOOP;

      -- Pedido de reposicion del movil (uno cada tres guardias, aprox.)
      IF random() < 0.33 THEN
        r := random();
        estado_sol := CASE WHEN dia <= 3 AND r < 0.5 THEN 'PENDIENTE' WHEN r < 0.72 THEN 'COMPLETADA'
                           WHEN r < 0.88 THEN 'PARCIAL' ELSE 'RECHAZADA' END;
        jef := coordinadores[1 + floor(random() * array_length(coordinadores, 1))::int];
        INSERT INTO solicitud_reposicion (movil_id, enfermero_id, fecha, estado, observaciones, motivo_resolucion,
                                          usuario_ultima_gestion_id, fecha_ultima_gestion, prioridad, es_interna,
                                          guardia_id, archivado, archivado_enfermero)
        VALUES (mov, enf, fin - interval '2 hours', estado_sol, '[demo] Reposición al cierre de la guardia',
                CASE WHEN estado_sol = 'RECHAZADA' THEN 'Sin stock en el depósito central' END,
                CASE WHEN estado_sol = 'PENDIENTE' THEN NULL ELSE jef END,
                CASE WHEN estado_sol = 'PENDIENTE' THEN NULL ELSE fin + make_interval(mins => 30 + floor(random() * 300)::int) END,
                CASE WHEN random() < 0.2 THEN 'URGENTE' ELSE 'NORMAL' END, false, g_id, dia > 60, dia > 60)
        RETURNING id INTO sol_id;
        INSERT INTO solicitud_reposicion_item (solicitud_id, insumo_id, cantidad_solicitada, cantidad_entregada, cantidad_actual_al_momento)
        SELECT sol_id, x.insumo_id, x.pedida,
               CASE estado_sol WHEN 'COMPLETADA' THEN x.pedida WHEN 'PARCIAL' THEN GREATEST(x.pedida / 2, 1) ELSE 0 END,
               GREATEST(x.cantidad_recomendada - x.pedida, 0)
          FROM (SELECT s.insumo_id, s.cantidad_recomendada, 1 + floor(random() * 5)::int AS pedida
                  FROM stock_estandar_movil s JOIN insumos i ON i.id = s.insumo_id
                 WHERE s.tipo_movil = tipo_mov AND NOT s.archivado AND i.tipo = 'CONSUMIBLE'
                 ORDER BY random() LIMIT 2 + floor(random() * 3)::int) x;
        IF estado_sol IN ('COMPLETADA', 'PARCIAL') THEN
          INSERT INTO solicitud_reposicion_gestion (solicitud_id, coordinador_id, accion, detalle, observaciones, fecha)
          SELECT sol_id, jef, 'ENTREGA', string_agg(i.nombre || ': ' || it.cantidad_entregada, ', '), NULL,
                 fin + interval '3 hours'
            FROM solicitud_reposicion_item it JOIN insumos i ON i.id = it.insumo_id WHERE it.solicitud_id = sol_id;
        END IF;
        IF estado_sol = 'RECHAZADA' THEN
          INSERT INTO solicitud_reposicion_gestion (solicitud_id, coordinador_id, accion, detalle, observaciones, fecha)
          VALUES (sol_id, jef, 'RECHAZO', 'Solicitud rechazada', 'Sin stock en el depósito central', fin + interval '3 hours');
        END IF;
        IF dia <= 14 THEN
          INSERT INTO notificaciones (usuario_id, solicitud_id, mensaje, leida, fecha_creacion, tipo, compartida)
          VALUES (jef, sol_id, 'Nueva solicitud de reposición del móvil', dia > 2, fin - interval '2 hours',
                  'SOLICITUD_REPOSICION_NUEVA', false);
        END IF;
      END IF;
    END LOOP;
  END LOOP;

  -- Mantenimientos de los equipos en servicio (uno o dos en el periodo)
  ALTER TABLE mantenimientos_equipos DISABLE TRIGGER trg_mantenimientos_equipos_inmutables;
  INSERT INTO mantenimientos_equipos (equipo_id, tipo, fecha_realizacion, responsable_id, actor_id, observaciones,
                                      actor_nombre_snapshot, responsable_nombre_snapshot, tipo_equipo_snapshot,
                                      numero_serie_snapshot, marca_snapshot, modelo_snapshot)
  -- Solo preventivos: un correctivo real lleva su movimiento de envio y recepcion
  SELECT e.id, 'PREVENTIVO',
         (current_date - (5 + floor(random() * 170)::int)),
         enf_u.id, jef_u.id, '[demo] Revisión periódica',
         jef_u.nombre || ' ' || jef_u.apellido, enf_u.nombre || ' ' || enf_u.apellido,
         e.tipo_equipo_id, e.numero_serie, e.marca, e.modelo
    FROM equipos_medicos e
    CROSS JOIN generate_series(1, 2) AS vez
    CROSS JOIN LATERAL (SELECT id, nombre, apellido FROM usuarios WHERE id = enfermeros[1 + (e.id % array_length(enfermeros, 1))::int]) enf_u
    CROSS JOIN LATERAL (SELECT id, nombre, apellido FROM usuarios WHERE id = coordinadores[1 + (e.id % array_length(coordinadores, 1))::int]) jef_u
   WHERE e.estado <> 'BAJA' AND e.tipo_equipo_id IS NOT NULL AND (vez = 1 OR random() < 0.4);
  ALTER TABLE mantenimientos_equipos ENABLE TRIGGER trg_mantenimientos_equipos_inmutables;
END $$;

-- ─── 8. Resumen ──────────────────────────────────────────────────────────────
SELECT rol, count(*) AS usuarios, string_agg(username, ', ' ORDER BY username) AS cuentas
  FROM usuarios GROUP BY rol ORDER BY rol;
SELECT 'guardias' AS tabla, count(*) FROM guardias
UNION ALL SELECT 'controles', count(*) FROM control_movil
UNION ALL SELECT 'incidentes', count(*) FROM incidentes
UNION ALL SELECT 'consumos', count(*) FROM consumo_insumo
UNION ALL SELECT 'reposiciones', count(*) FROM solicitud_reposicion
UNION ALL SELECT 'notificaciones', count(*) FROM notificaciones
UNION ALL SELECT 'mantenimientos', count(*) FROM mantenimientos_equipos;
SELECT m.numero_interno, m.tipo_movil,
       (SELECT count(*) FROM stock_estandar_movil s WHERE s.tipo_movil = m.tipo_movil AND NOT s.archivado) AS planilla,
       (SELECT count(*) FROM movil_insumo mi WHERE mi.movil_id = m.id AND mi.cantidad_actual > 0) AS con_stock
  FROM moviles m ORDER BY 1;

COMMIT;
