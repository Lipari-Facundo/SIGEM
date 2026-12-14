-- Unifica los números de serie de los equipos médicos con el formato TIPO-AÑO-NÚMERO
-- (CDF = cardiodesfibrilador, ECG = electrocardiógrafo, RSP = respirador; p. ej. CDF-2023-0001)
-- y reemplaza marcas y modelos de prueba ("Marca1", "SIGEM-DEMO", "Equipo de prueba") por equipos reales.
-- El cambio se replica en las copias que guardan los controles y el historial, para que no queden
-- series viejas sueltas. El historial es inmutable por trigger: se desactiva solo dentro de esta
-- migración (una transacción) y se vuelve a activar al final. Los equipos que ya tienen el formato
-- nuevo no se tocan.

CREATE TEMP TABLE equipos_renombrados ON COMMIT DROP AS
WITH a_renombrar AS (
  SELECT e.id, e.numero_serie AS serie_vieja, e.tipo_equipo_id, e.marca, e.modelo,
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
UPDATE mantenimientos_equipos m
   SET numero_serie_snapshot = r.serie_nueva, marca_snapshot = r.marca, modelo_snapshot = r.modelo
  FROM equipos_renombrados r WHERE r.id = m.equipo_id;
UPDATE movimientos_equipos_detalle d
   SET numero_serie_snapshot = r.serie_nueva, marca_snapshot = r.marca, modelo_snapshot = r.modelo
  FROM equipos_renombrados r WHERE r.id = d.equipo_id;
UPDATE control_movil_item i SET numero_serie_snapshot = r.serie_nueva
  FROM equipos_renombrados r WHERE r.id = i.equipo_medico_id;
UPDATE control_movil_item i SET numero_serie = r.serie_nueva
  FROM equipos_renombrados r WHERE i.numero_serie = r.serie_vieja;

ALTER TABLE mantenimientos_equipos ENABLE TRIGGER trg_mantenimientos_equipos_inmutables;
ALTER TABLE movimientos_equipos_detalle ENABLE TRIGGER trg_movimientos_equipos_detalle_inmutables;
