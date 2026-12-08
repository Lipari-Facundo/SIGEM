-- Recuperación de contraseña por enlace enviado al mail.
-- Solo se guarda el hash SHA-256 del token: el token en claro viaja únicamente en el mail.
CREATE TABLE IF NOT EXISTS tokens_recuperacion (
    id          BIGSERIAL PRIMARY KEY,
    usuario_id  BIGINT NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    token_hash  VARCHAR(64) NOT NULL,
    creado_en   TIMESTAMP WITH TIME ZONE NOT NULL,
    vence_en    TIMESTAMP WITH TIME ZONE NOT NULL,
    usado_en    TIMESTAMP WITH TIME ZONE
);

CREATE UNIQUE INDEX IF NOT EXISTS ux_tokens_recuperacion_hash ON tokens_recuperacion (token_hash);
CREATE INDEX IF NOT EXISTS ix_tokens_recuperacion_usuario ON tokens_recuperacion (usuario_id);
