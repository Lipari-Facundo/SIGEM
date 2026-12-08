# Referencia de deploy

## Variables de entorno

### Render (backend)

| Variable | Uso | Notas |
|---|---|---|
| `SIGEM_DB_URL` | JDBC de Supabase | Session pooler: `jdbc:postgresql://<pooler-host>:5432/postgres?sslmode=require` |
| `SIGEM_DB_USERNAME` | Usuario | `postgres.<project-ref>` |
| `SIGEM_DB_PASSWORD` | Contraseña | Solo en Render, nunca en el repo |
| `SIGEM_JWT_SECRET_BASE64` | Firma JWT HS384 | Base64 de 48–63 bytes. Cambiarlo desloguea a todos |
| `SIGEM_CORS_ORIGINS` | Orígenes permitidos | URL de Netlify, separadas por coma |
| `SIGEM_DB_POOL_SIZE` | Hikari max pool | Default 4; el pooler admite pocas conexiones |
| `PORT` | Puerto | Lo inyecta Render; default local 8081 |

### Netlify (frontend)

| Variable | Uso |
|---|---|
| `VITE_API_URL` | `https://<servicio>.onrender.com/api` |

## Diagnóstico de Flyway en producción

1. Leer el log de arranque en Render: identificar la versión que falla y el mensaje.
2. Consultar el historial (solo lectura) en Supabase SQL editor:
   ```sql
   SELECT installed_rank, version, description, success, checksum
   FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 10;
   ```
3. Casos:
   - **Checksum mismatch**: restaurar el archivo original desde git (`git log -p -- <archivo>`), redeploy. El cambio deseado va en una migración nueva.
   - **`success = false`** en la última fila: la migración falló a mitad. **Detenerse y avisar al usuario**: corregirlo implica intervención manual en la base (decisión del responsable, ver `docs/MIGRACIONES_AUTOMATICAS.md`).
   - **Lock / timeout**: otra instancia (local o redeploy anterior) tiene la base tomada; esperar o cerrar instancias locales.

## Rollback

- Frontend: en Netlify, "Publish deploy" sobre un deploy anterior (instantáneo).
- Backend: en Render, "Rollback" a un deploy anterior **solo si no hubo migraciones nuevas**; si las hubo, el código viejo puede fallar el `validate` de Hibernate. En ese caso, corregir hacia adelante con una nueva migración/commit.
