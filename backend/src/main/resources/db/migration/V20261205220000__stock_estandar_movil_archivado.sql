ALTER TABLE stock_estandar_movil
    ADD COLUMN IF NOT EXISTS archivado boolean NOT NULL DEFAULT false;
