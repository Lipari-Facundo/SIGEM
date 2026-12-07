-- Fase 3: el rol COORD_ENF (Coordinador de Enfermería - Equipos Médicos) se fusiona en JEF
-- (Coordinador de Enfermería), que ya tenía todos sus permisos.
UPDATE usuarios SET rol = 'JEF' WHERE rol = 'COORD_ENF';
