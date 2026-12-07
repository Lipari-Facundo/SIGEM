-- Fase 6: los usuarios nuevos reciben una contraseña temporal por mail y deben cambiarla
-- en el primer ingreso. Los usuarios existentes no quedan obligados (DEFAULT FALSE).
ALTER TABLE usuarios
    ADD COLUMN IF NOT EXISTS debe_cambiar_password BOOLEAN NOT NULL DEFAULT FALSE;
