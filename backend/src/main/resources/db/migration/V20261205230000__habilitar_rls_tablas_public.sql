-- Activa Row Level Security en todas las tablas del esquema public.
-- Sin politicas, la API publica de Supabase (roles anon/authenticated) no puede leer ni escribir.
-- El backend se conecta como dueno de las tablas, que no esta sujeto a RLS, y sigue funcionando igual.
DO $$
DECLARE
    t record;
BEGIN
    -- flyway_schema_history queda afuera: Flyway la tiene bloqueada mientras migra y el ALTER se quedaria esperando.
    FOR t IN SELECT tablename FROM pg_tables
             WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history' LOOP
        EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY', t.tablename);
    END LOOP;
END
$$;

-- Las vistas corren con los permisos de su dueno y saltearian RLS: que usen los del que consulta.
ALTER VIEW IF EXISTS public.vw_asignaciones_equipos_activas_sin_tipo SET (security_invoker = true);
