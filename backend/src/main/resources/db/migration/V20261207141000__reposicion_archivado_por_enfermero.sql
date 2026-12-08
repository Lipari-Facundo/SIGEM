-- Fase 3: el enfermero archiva sus propias solicitudes sin afectar el historial del coordinador.
ALTER TABLE solicitud_reposicion
    ADD COLUMN IF NOT EXISTS archivado_enfermero BOOLEAN NOT NULL DEFAULT FALSE;
