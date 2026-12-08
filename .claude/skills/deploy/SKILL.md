---
name: deploy
description: Checklist para desplegar SIGEM - backend Docker en Render, frontend en Netlify, base PostgreSQL en Supabase con migraciones Flyway. Usar solo cuando el usuario pida explícitamente desplegar, revisar un deploy fallido o configurar variables de entorno de producción.
disable-model-invocation: true
---

# Deploy (Render + Netlify + Supabase)

Desplegar afecta producción. **No** hacer push, disparar deploys ni cambiar variables sin confirmación explícita del usuario en este pedido.

Detalle de variables y diagnóstico: [referencia.md](referencia.md).

## Antes de desplegar

1. Rama `main` limpia y al día: `git status`, `git log origin/main..HEAD --oneline`.
2. `/verificar-cambios` en verde (tests backend, lint y build frontend).
3. Si hay migraciones nuevas: revisarlas una por una. Al arrancar, el backend en Render las aplica **sobre la base de producción de Supabase**. Si son destructivas o pesadas, avisar al usuario y sugerir backup previo (Supabase > Database > Backups).
4. Si cambió el contrato de la API, desplegar **primero el backend** y después el frontend.

## Backend → Render

- Se construye con `backend/Dockerfile` (multi-stage, Maven + JRE 21, `-XX:MaxRAMPercentage=75` por el plan de 512 MB).
- Disparo: push a `main` (auto-deploy) o "Manual Deploy" en Render. Con el MCP de Render: `list_services` → `list_deploys` / `get_deploy` para seguir el estado; `trigger_deploy` solo con OK del usuario.
- Verificar: logs con `Successfully applied N migrations` (o `Schema ... is up to date`) y `Started BackendApplication`. Luego probar `POST /api/auth/login` desde el frontend.

## Frontend → Netlify

- Config en `frontend/netlify.toml` (`npm run build`, publica `dist`, redirect SPA). En Netlify el *base directory* debe ser `frontend`.
- `VITE_API_URL` debe apuntar al backend de Render **con** `/api`. Al ser variable de build, cambiarla exige redeploy.
- Verificar: abrir la URL, loguearse, navegar a una ruta profunda y recargar (prueba el redirect SPA).

## Después

- Revisar que `SIGEM_CORS_ORIGINS` en Render incluya la URL exacta de Netlify (sin `/` final).
- Contar al usuario: qué se desplegó (commit), migraciones aplicadas, verificación hecha.
- Si se usaron herramientas del MCP de Render, enviar el feedback que pide ese servidor.

## Errores comunes

- **Render: el servicio no arranca, `FlywayValidateException`** → checksum cambiado (alguien editó una migración) o migración fallida. No usar `repair`; ver [referencia.md](referencia.md).
- **Render: `Schema-validation: missing column`** → entidad nueva sin migración.
- **Render: `too many connections` / `MaxClientsInSessionMode`** → pooler de Supabase saturado: bajar `SIGEM_DB_POOL_SIZE`, cerrar backends locales conectados a Supabase.
- **Render: OOM / reinicios** → el plan free tiene 512 MB; no subir `MaxRAMPercentage`.
- **Render: primer request lento (~1 min)** → el plan free duerme el servicio; no es un error.
- **Frontend: errores CORS** → origen de Netlify no está en `SIGEM_CORS_ORIGINS`.
- **Frontend: llama a `localhost:8081` en prod** → falta `VITE_API_URL` en Netlify o se cambió sin redeploy.
- **Login devuelve 500 tras rotar el secreto** → `SIGEM_JWT_SECRET_BASE64` debe decodificar a 48–63 bytes (HS384).
