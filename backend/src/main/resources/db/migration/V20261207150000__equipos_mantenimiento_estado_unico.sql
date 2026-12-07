-- Fase 5: el estado histórico MANTENIMIENTO (pantalla vieja de asignación) es el mismo que
-- EN_MANTENIMIENTO del módulo de equipos médicos. Se unifican para que esos equipos puedan
-- recibirse de mantenimiento. El valor se mantiene en el CHECK por compatibilidad.
UPDATE equipos_medicos
SET estado = 'EN_MANTENIMIENTO'
WHERE estado = 'MANTENIMIENTO';
