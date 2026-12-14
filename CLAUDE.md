# SIGEM — Sistema Integral de Gestión de Emergencias Médicas

Monorepo con dos apps independientes. Todo el dominio (código, mensajes, commits) está en **español**.

## Stack

- **backend/**: Java 21, Spring Boot 3.5 (Web, Data JPA, Security, Validation), JWT (jjwt 0.12, HS384), Flyway, PostgreSQL (Supabase en prod), OpenPDF. Build con Maven wrapper. Sin Lombok.
- **frontend/**: React 19 + Vite 8, react-router 7, axios, recharts, jspdf. Código en `.jsx` (solo `main.tsx` es TS).
- **Deploy**: backend en Render (Docker, `backend/Dockerfile`), frontend en Netlify (`frontend/netlify.toml`), base en Supabase.
- **No hay CI** en el repo (`.github/` solo tiene restos locales ignorados). La verificación es local.

## Comandos (Windows; desde la carpeta indicada)

| Qué | Dónde | Comando |
|---|---|---|
| Tests backend (H2 en memoria, ~1 min) | `backend/` | `./mvnw.cmd -B test` |
| Un test puntual | `backend/` | `./mvnw.cmd -B test -Dtest=NotificacionServiceTest` |
| Compilar sin tests | `backend/` | `./mvnw.cmd -B -q compile` |
| Correr backend contra Supabase (PRODUCCIÓN, evitar) | `backend/` | `.\scripts\run-supabase-local.ps1` (pide la contraseña) |
| Clonar Supabase → `sigem_dev` local (solo lee Supabase; backend apagado) | `backend/` | `.\scripts\clone-supabase-to-local.ps1` (pide la contraseña; `-SkipDump` reusa el último dump) |
| Correr backend contra Postgres local (Docker, base `sigem_dev`) | `backend/` | `.\scripts\run-local-docker.ps1` (1ª vez `-Seed`: crea `admin`/`admin123`) |
| Cargar datos demo (backend local corriendo) | `backend/` | `.\scripts\seed-local-demo.ps1` (usuarios de cada rol con `Demo1234` puesta en la base, 6 móviles, equipos médicos). Los usuarios creados por la app reciben contraseña temporal por mail |
| Limpiar inconsistencias y cargar 90 días de actividad para los reportes (solo Docker local, repetible) | `backend/` | `.\scripts\cargar-datos-reportes-local.ps1` |
| Backup completo de PRODUCCIÓN en SQL de texto (solo lee; pide la contraseña; queda en `%USERPROFILE%\SIGEM-backups`) | `backend/` | `.\scripts\backup-supabase.ps1` |
| Limpiar PRODUCCIÓN y cargar demo (borra usuarios y actividad; exige backup del día y confirmación escrita; una transacción) | `backend/` | `.\scripts\aplicar-limpieza-produccion.ps1` |
| Instalar frontend | `frontend/` | `npm ci` |
| Dev server (proxy `/api` → `:8081`) | `frontend/` | `npm run dev` |
| Lint frontend | `frontend/` | `npm run lint` |
| Build frontend (tsc + vite) | `frontend/` | `npm run build` |

Línea base (2026-12-07): 71 tests backend, 66 pasan y 5 se saltean (`FlywayPostgresIntegrationTest`, necesita `SIGEM_FLYWAY_TEST_URL`). Lint y build del frontend en verde.

**ESLint** cubre `.ts/.tsx` y también `.js/.jsx` (desde 2026-12-07). Las reglas del React Compiler (`immutability`, `set-state-in-effect`, `purity`) quedan como aviso; los errores (variables sin definir o sin usar, claves duplicadas) cortan el lint.

## Arquitectura

- Backend en capas clásicas bajo `com.sigem.backend`: `controller` → `service` → `repository` (Spring Data JPA) → `model` (entidades + enums). `dto/` para entrada/salida, `exception/ApiExceptionHandler` traduce excepciones a `{ "message": ... }`.
- Seguridad: `SecurityConfig` (reglas por URL y método) **y** `@PreAuthorize` en cada endpoint. Roles en `model/Rol.java`: `ENF, JEF, DES, ADM, DIR` (COORD_ENF se fusionó en JEF). ADM es revisor: solo lectura en depósito, reposiciones y solicitudes internas. JWT en `security/`.
- Esquema: lo manda **Flyway** (`backend/src/main/resources/db/migration`, versión `VyyyyMMddHHmmss__descripcion.sql`). Hibernate solo valida (`ddl-auto=validate`). Tests usan H2 con `create-drop` y Flyway apagado.
- Perfiles: default (prod/Render), `test` (H2), `migration`, `local`, `bootstrap` (crea datos demo; solo en base desechable).
- Frontend UI común: pestañas con `components/ui/Tabs` (nunca estilos inline mezclando `border` y `borderColor`), mensajes de éxito con `hooks/useMensajeTemporal`, fechas del servidor con `utils/fechas` (vienen en UTC sin zona), listas con `utils/listas.comoLista`, validaciones por campo con `utils/validaciones` (+ clases `.campo-error`/`.campo-invalido`), informes PDF con `utils/pdf` (encabezado, pie y nombre de archivo comunes), encabezado fijo con la clase `sigem-sticky-top`.
- Frontend: `src/pages/<Pantalla>.jsx` (+ `.css`), todas las llamadas HTTP en `src/services/api.js` (un objeto `xxxService` por módulo), rutas y roles en `src/App.jsx` (`PrivateRoute roles=[...]`), menú en `src/components/Sidebar.jsx`, UI compartida en `src/components/ui`, tokens en `src/styles/tokens.css`.
- Docs de dominio y migraciones: `docs/MIGRACIONES_AUTOMATICAS.md`, `docs/EQUIPOS_MEDICOS_MIGRACION_SEGURA.md`.

## Convenciones

- Nombres de clases, métodos, variables y mensajes de error en español (`listarOperativos`, `buscarPorId`, "Móvil no encontrado...").
- Inyección por constructor (no `@Autowired` en campos). DTOs con getters/setters explícitos.
- Errores: preferir `ResourceNotFoundException` (404) y `ResourceConflictException` (409); `IllegalArgumentException` → 400. Código viejo usa `RuntimeException` (→ 400): no copiar ese patrón en código nuevo.
- Comentarios de endpoint con el ticket Jira: `// PP1-76 — Consultar Móviles`.
- Tests: JUnit 5 + Mockito (`@ExtendWith(MockitoExtension.class)`, service construido a mano en `@BeforeEach`), nombre del método describe el comportamiento en español (`nuevaSolicitudCreaUnaUnicaNotificacion...`). Tests de persistencia con `@DataJpaTest` + `H2TestDataSourceGuard`.
- Commits: `PP1-<n>: <descripción en español>` cuando hay ticket; si no, imperativo en español ("Limitar el pool de conexiones a la base"). **Sin** líneas `Co-Authored-By` ni "Generated with Claude Code".
- Fechas/horas en UTC (`-Duser.timezone=UTC` en tests y Docker).

## Siempre

- Cambios de esquema → **nueva** migración Flyway + ajustar la entidad JPA. Skill: `/nueva-migracion-flyway`.
- Endpoint nuevo → regla en `SecurityConfig` **y** `@PreAuthorize` con los mismos roles; ruta/menú del frontend con roles coherentes.
- Mantener las credenciales en variables de entorno (`SIGEM_DB_*`, `SIGEM_JWT_SECRET_BASE64`, `SIGEM_BREVO_API_KEY`, `SIGEM_MAIL_FROM`, `VITE_API_URL`). Sin Brevo no se envía el mail; la contraseña temporal solo se escribe en el log si `SIGEM_MAIL_LOG_CREDENCIALES=true` (lo activa `run-local-docker.ps1`; nunca en Render).
- Correr la verificación (`/verificar-cambios`) antes de dar una tarea por terminada y reportar los resultados reales.

## Nunca

- Editar una migración ya existente en `db/migration` (rompe el checksum en Supabase) ni tocar `flyway_schema_history` a mano.
- Habilitar `ddl-auto=update`, `baseline-on-migrate`, `flyway clean`/`repair` ni ejecutar `schema.sql` (es heredado, no es fuente de verdad).
- Apuntar tests, el perfil `bootstrap` o los scripts de seed a Supabase (es la base de PRODUCCIÓN) o a una base compartida. Para probar, usar el Postgres local en Docker. Única excepción: `aplicar-limpieza-produccion.ps1`, solo a pedido explícito del equipo, con backup del día y ensayo previo sobre una copia local.
- Commitear secretos. `backend/src/main/resources/application-local.properties` **está trackeado y tiene credenciales locales**: no leerlo, no copiar su contenido, no agregar más.
- Hacer push, deploy o cambios en Render/Netlify/Supabase sin pedido explícito.
- Tocar `local_test.java` / `remoto_test.java` (raíz, UTF-16, no forman parte del build).

## Modo de trabajo

**Prioridad**: las instrucciones explícitas del usuario ("hacelo directo", "sin plan", "sin tests") mandan sobre cualquier skill, incluido Superpowers.
Antes de empezar, clasificar el pedido y decirlo en una línea (`Modo: CHICO — typo en Sidebar.jsx`):

- **CHICO** (1-2 archivos, cambio obvio, typo, texto/estilo): sin brainstorming ni plan. Cambio directo, test si corresponde, `verification-before-completion`.
- **MEDIANO** (3-6 archivos o lógica nueva acotada): `brainstorming` corto (máx. 3 preguntas), `writing-plans` breve y `executing-plans` en la misma sesión. Sin subagentes.
- **GRANDE** (feature nueva, refactor amplio, arquitectura): flujo completo con `using-git-worktrees`, `writing-plans` y `subagent-driven-development`, **pidiendo OK antes de lanzar subagentes**.
- **BUG** (cualquier tamaño): siempre `systematic-debugging`; reproducir y encontrar la causa antes de tocar código.
- **SIEMPRE**: `verification-before-completion` = `/verificar-cambios` (tests/lint/build según lo tocado) y leer la salida antes de decir "listo". Si algo no se pudo correr, decirlo.
- **TDD** solo donde ya hay tests (services del backend: `backend/src/test/java/.../service/`). El frontend no tiene tests: verificar con build + prueba manual o `example-skills:webapp-testing`.
- MEDIANO y GRANDE cierran con `/code-review` sobre el diff; `security-review` si se tocó auth/JWT/`SecurityConfig`.
- Si Superpowers no está instalado, se aplica lo mismo a mano: plan corto en el chat, test que falla, verificación.

## Límites de consumo

- Antes de una tarea MEDIANA o GRANDE, estimar el costo en una línea (archivos a leer, subagentes, pasos). Si es alto (>15 archivos, subagentes o varias fases), esperar OK.
- Máximo 3 subagentes en paralelo, y ninguno sin avisar antes.
- Tras 2 intentos fallidos con el mismo enfoque: frenar, explicar qué falló y proponer alternativas. Nada de reintentos en bucle.
- Leer con Grep/Glob y por rangos de líneas; no releer archivos ya leídos; filtrar salidas largas (`head`, `tail`, `grep`, `-q`). Para Maven, leer `target/surefire-reports/*.txt` en vez de toda la salida.
- No abrir `node_modules`, `dist`, `target`, lockfiles, `*.bak` ni `local_test.java`/`remoto_test.java` (también están bloqueados en `.claude/settings.json`).
- Al terminar cada fase de un plan, informar el contexto usado (`/context` o estimación); si pasa del 60%, recomendar `/compact` o `/clear`.
- Respuestas finales de máximo 8 líneas: qué cambió, qué se verificó, qué falta.

## Skills del proyecto (`.claude/skills/`)

- `/nuevo-endpoint` — endpoint REST completo (DTO, service, controller, seguridad, test).
- `/nueva-migracion-flyway` — cambio de esquema seguro.
- `/nueva-pantalla-frontend` — página React + servicio + ruta + menú.
- `/verificar-cambios` — checklist de verificación antes de cerrar una tarea.
- `/deploy` — checklist de despliegue Render/Netlify/Supabase (solo a pedido).
