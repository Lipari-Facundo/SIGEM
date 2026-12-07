---
name: verificar-cambios
description: Verificación obligatoria antes de dar una tarea de SIGEM por terminada - corre los tests del backend (Maven), lint y build del frontend según lo que cambió, revisa riesgos (migraciones, seguridad, secretos) y reporta resultados reales. Usar al terminar cualquier cambio de código, antes de commitear o abrir un PR, o cuando se pida "verificá", "corré los tests" o "¿está todo bien?".
---

# Verificar cambios

## 1. Ver qué cambió

```bash
git status --short
git diff --stat
```
Decidir qué partes correr: `backend/` → paso 2; `frontend/` → paso 3; ambos → los dos (en paralelo si se puede).

## 2. Backend (desde `backend/`)

```bash
./mvnw.cmd -B test
```
- Esperado hoy: `Tests run: 71, Failures: 0, Errors: 0, Skipped: 5` (o más tests si agregaste). Los 5 skipped son `FlywayPostgresIntegrationTest`, que necesita Postgres.
- Para iterar rápido: `./mvnw.cmd -B test -Dtest=NombreDelTest` y al final la suite completa.
- Ante fallas, leer `backend/target/surefire-reports/<Clase>.txt` en vez de la salida entera.
- Tarda ~1-2 min; correrlo en background si hay otra cosa para hacer.

## 3. Frontend (desde `frontend/`)

```bash
npm ci          # solo si no existe node_modules o cambió package-lock.json
npm run lint
npm run build
```
- El **build** es la validación real de los `.jsx` (ESLint solo cubre `.ts/.tsx`).
- El warning "Some chunks are larger than 500 kB" ya existía; no es una falla.
- `dist/` está ignorado por git; no commitearlo.

## 4. Revisión de riesgos (mirar el diff)

- [ ] ¿Se modificó una migración existente en `db/migration`? → **revertir** y crear una nueva.
- [ ] ¿Entidad JPA cambiada sin migración (o al revés)? → `/nueva-migracion-flyway`.
- [ ] ¿Endpoint nuevo/cambiado? → roles iguales en `SecurityConfig` y `@PreAuthorize`, y en `App.jsx`/`Sidebar.jsx`.
- [ ] ¿Lógica nueva en un service sin test? → agregarlo.
- [ ] ¿Aparecen contraseñas, tokens, URLs de Supabase con credenciales o archivos `.env`? → sacarlos.
- [ ] ¿Cambios en auth/JWT/SecurityConfig? → correr también `/security-review`.

## 5. Revisión de código

Para tareas no triviales, terminar con `/code-review` sobre el diff (y `/simplify` si quedó código repetido).

## 6. Reporte

Informar en una tabla corta: comando, resultado (OK / falla / no corrido y por qué), cantidad de tests. Nunca decir "todo funciona" si algo no se corrió.

## Errores comunes

- **`mvnw.cmd` no encontrado / permiso**: correr desde `backend/`. En Git Bash es `./mvnw.cmd`; en PowerShell `.\mvnw.cmd`.
- **Tests intentan conectarse a Postgres/Supabase**: `H2TestDataSourceGuard` lo bloquea a propósito. No "arreglarlo" desactivando el guard; revisar que el test use el perfil `test` (surefire ya lo activa) y no defina otra URL.
- **`BackendApplicationTests` falla con error de bean**: suele ser un constructor nuevo con dependencia que no existe como bean, o un ciclo.
- **Tests dependen de la hora**: todo corre en UTC (`-Duser.timezone=UTC`); usar `LocalDateTime` con cuidado y fijar fechas en los tests.
- **`npm run build` falla con error de TypeScript en `main.tsx`/`vite.config.ts`**: es `tsc -b`; corregir tipos, no borrar el paso.
- **Puerto 8081 ocupado** al probar a mano: hay otra instancia del backend corriendo (además consume conexiones del pool de Supabase).
