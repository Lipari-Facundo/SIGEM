---
name: nueva-migracion-flyway
description: Crear una migración Flyway segura para PostgreSQL/Supabase en SIGEM (agregar tabla, columna, índice, restricción o dato de catálogo) y alinear la entidad JPA. Usar siempre que un cambio toque el esquema de la base, cuando Hibernate falle con "Schema-validation" o cuando se pida "agregar un campo/tabla".
---

# Nueva migración Flyway

Ubicación: `backend/src/main/resources/db/migration/`. Referencia completa: `docs/MIGRACIONES_AUTOMATICAS.md`.

## Reglas duras

- **Nunca** editar, renombrar ni borrar una migración existente: Supabase ya registró su checksum y el arranque falla.
- **Nunca** `flyway clean`, `repair`, `baseline`, ni `ddl-auto=update`. No ejecutar `schema.sql`.
- No tocar `flyway_schema_history` a mano.
- Las migraciones corren al arrancar el backend en Render, contra producción. Si fallan, el servicio no levanta.

## Pasos

1. **Nombre**: `V<yyyyMMddHHmmss>__<descripcion_snake_case>.sql`, con timestamp UTC actual y mayor que la última versión existente:
   ```bash
   ls backend/src/main/resources/db/migration | sort | tail -3
   date -u +%Y%m%d%H%M%S
   ```
   (`out-of-order=true` está activo, pero igual usar siempre un timestamp creciente.)

2. **SQL idempotente y aditivo** (Postgres):
   ```sql
   ALTER TABLE stock_estandar_movil
       ADD COLUMN IF NOT EXISTS archivado boolean NOT NULL DEFAULT false;

   CREATE TABLE IF NOT EXISTS nueva_tabla (
       id BIGSERIAL PRIMARY KEY,
       movil_id BIGINT NOT NULL REFERENCES movil(id),
       creado_en TIMESTAMP NOT NULL DEFAULT now()
   );
   CREATE INDEX IF NOT EXISTS idx_nueva_tabla_movil ON nueva_tabla(movil_id);
   ```
   - Columna `NOT NULL` en tabla con datos → siempre con `DEFAULT` o en dos pasos (agregar nullable, `UPDATE`, `SET NOT NULL`).
   - Cambios destructivos (DROP, cambiar tipo, renombrar) → frenar y pedir confirmación explícita al usuario; preferir agregar columna nueva y migrar datos.
   - Comentar arriba con `--` el porqué del cambio, en español.

3. **RLS en tablas nuevas**: la migración `V20261205230000__habilitar_rls_tablas_public.sql` solo activó RLS en las tablas que existían. Toda tabla nueva debe incluir:
   ```sql
   ALTER TABLE public.nueva_tabla ENABLE ROW LEVEL SECURITY;
   ```
   (Sin políticas: la API pública de Supabase queda bloqueada; el backend, dueño de las tablas, no se ve afectado.) Vistas nuevas: `SET (security_invoker = true)`.

4. **Entidad JPA** en `model/`: reflejar exactamente nombres de tabla/columna, tipos y nullability. Hibernate corre `validate` en prod: cualquier diferencia rompe el arranque.

5. **Tests**: los tests usan H2 con `create-drop` (no ejecutan la migración), así que validan la entidad, no el SQL. Para validar el SQL:
   - **Recomendado**: probarla sobre una copia de producción. `.\scripts\clone-supabase-to-local.ps1` (lo corre el usuario: pide la contraseña; o `-SkipDump` para reusar el último dump) y después `.\scripts\run-local-docker.ps1`: Flyway aplica solo la migración nueva sobre datos reales y Hibernate valida. Si falla, ajustar y repetir el clon.
   - Alternativa sin datos: `.\scripts\run-local-docker.ps1` sobre la base local vacía/demo.
   - `FlywayPostgresIntegrationTest` corre solo con `SIGEM_FLYWAY_TEST_URL=jdbc:postgresql://...` (base desechable). Si agregás una versión y ese test cuenta migraciones, actualizar sus expectativas.

6. **Actualizar** la tabla de migraciones de `docs/MIGRACIONES_AUTOMATICAS.md` si el cambio es relevante.

7. `/verificar-cambios`.

## Errores comunes

- **`Validate failed: Migration checksum mismatch`**: alguien editó una migración aplicada. Revertir el archivo al contenido original (git) y crear una migración nueva con el cambio.
- **`Schema-validation: missing column [x] in table [y]`**: falta la migración o el nombre en `@Column` no coincide (Hibernate usa snake_case).
- **`Schema-validation: wrong column type`**: p. ej. `integer` vs `Long` → usar `BIGINT`; `boolean` vs `Boolean` está bien; `TEXT` vs `@Column(length=...)` puede requerir `columnDefinition`.
- **La migración queda colgada en Supabase**: un `ALTER` esperando un lock (como pasó con `flyway_schema_history` en la migración de RLS). Evitar tocar tablas que Flyway tiene bloqueadas y operaciones largas sobre tablas grandes.
- **Sintaxis H2 vs Postgres**: el SQL de migración es solo Postgres (`DO $$ ... $$`, `IF NOT EXISTS` en columnas); no hace falta que corra en H2.
- **Demasiadas conexiones** al probar contra Supabase: el pooler admite pocas; `SIGEM_DB_POOL_SIZE` (default 4) y cerrar instancias locales viejas.
