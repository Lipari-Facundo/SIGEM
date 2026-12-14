-- El electrocardiógrafo cargado antes del módulo de Equipos médicos (nombre "Electrocardiograma", serie
-- INS-…, sin tipo) pasa al módulo con el formato de serie unificado TIPO-AÑO-NÚMERO (ECG-2024-0011), con
-- marca y modelo reales, igual que los demás electrocardiógrafos. Así aparece en la pantalla de Equipos
-- médicos y el Tablero deja de mostrar una serie con otro formato.
-- No tiene asignaciones, mantenimientos, movimientos ni controles asociados (no hay historial que tocar).
-- Idempotente: una vez convertido ya tiene tipo y no vuelve a entrar.

WITH a_convertir AS (
  SELECT e.id, row_number() OVER (ORDER BY e.id) AS n
    FROM equipos_medicos e
   WHERE e.tipo_equipo_id IS NULL
     AND e.nombre ILIKE 'electrocardiogra%'
), ultimo AS (
  SELECT COALESCE(max(substring(numero_serie FROM '[0-9]{4}$')::int), 0) AS numero
    FROM equipos_medicos
   WHERE numero_serie ~ '^ECG-[0-9]{4}-[0-9]{4}$'
)
UPDATE equipos_medicos e
   SET tipo_equipo_id = 'ELECTROCARDIOGRAFO',
       nombre = 'Electrocardiógrafo',
       numero_serie = 'ECG-' || (2021 + (e.id % 5)) || '-' || lpad((u.numero + c.n)::text, 4, '0'),
       marca = COALESCE(NULLIF(trim(e.marca), ''), (ARRAY['Mindray', 'GE Healthcare'])[1 + c.n % 2]),
       modelo = COALESCE(NULLIF(trim(e.modelo), ''), (ARRAY['BeneHeart R12', 'MAC 2000'])[1 + c.n % 2])
  FROM a_convertir c CROSS JOIN ultimo u
 WHERE c.id = e.id;
