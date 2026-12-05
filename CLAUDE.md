# SIGEM — Sistema Integral de Gestión de Emergencias Médicas

Monorepo: Spring Boot API (`backend/`) + React SPA (`frontend/`). Domain language, identifiers, UI text and docs are in **Spanish**; keep new code consistent (e.g. `SolicitudReposicion`, `listarDeUsuario`).

## Commands (verified)
- Backend tests: `cd backend && sh mvnw -q test` (~1 min, H2 in-memory, profile `test` set by surefire). Single class: `sh mvnw -q test -Dtest=ControlMovilServiceTest`. Read results with `grep 'Tests run' target/surefire-reports/*.txt` instead of the noisy log.
- Backend run: `cd backend && sh mvnw spring-boot:run` on port **8081**; needs `SIGEM_DB_URL`, `SIGEM_DB_USERNAME`, `SIGEM_DB_PASSWORD`, `SIGEM_JWT_SECRET_BASE64` (48–63 random bytes, Base64). Local Postgres: `docker compose up -d db` in `backend/` (port 5433).
- Frontend: `cd frontend && npm ci`, then `npm run lint`, `npm run build` (tsc + vite), `npm run dev` (port 5173).
- `mvnw` is not executable in git: use `sh mvnw`, don't chmod it in commits.

## Backend layout (`backend/src/main/java/com/sigem/backend/`)
- `controller/` REST under `/api/...`, roles via `@PreAuthorize("hasAnyRole(...)")` and `@AuthenticationPrincipal Usuario`.
- `service/` business logic, constructor injection, `@Transactional`. Largest: `InventarioMovilService` (~1.4k lines), `EquiposMedicosService`, `ControlMovilService`.
- `model/` JPA entities + enums; `dto/` request/response DTOs (`*DTO`, `*CreateDTO`); `repository/` Spring Data.
- `exception/` `ResourceNotFoundException` → 404, `ResourceConflictException` → 409, handled in `ApiExceptionHandler` as `{"message": ...}`.
- `security/` JWT (`JwtUtil`, `JwtAuthFilter`); URL rules in `config/SecurityConfig`.
- Roles (`model/Rol`): ENF enfermero, JEF coordinador de enfermería, COORD_ENF equipos médicos, DES despachador, ADM admin, DIR directivo.

## Database rules (important)
- Flyway owns the schema: `backend/src/main/resources/db/migration/V<yyyyMMddHHmmss>__<descripcion>.sql`. Hibernate runs `ddl-auto=validate`, so every entity change needs a migration.
- Never edit an applied migration, never enable baseline/clean/repair or `ddl-auto=update`, never run `schema.sql` (legacy). See `docs/MIGRACIONES_AUTOMATICAS.md`.
- Tests use H2 `create-drop` with Flyway off, so they don't validate migrations. `FlywayPostgresIntegrationTest` runs only when `SIGEM_FLYWAY_TEST_URL` points at a Postgres DB; it asserts migration counts, so update it when adding a migration.
- Profile `bootstrap` seeds demo users/data; never against shared data.

## Tests (`backend/src/test/java/...`)
- Service tests: JUnit 5 + Mockito (`@ExtendWith(MockitoExtension.class)`, build service with mocked repositories in `@BeforeEach`). Persistence: `@DataJpaTest`. Test method names are Spanish camelCase sentences (`nuevaSolicitudCreaUnaUnicaNotificacion...`).
- There are no frontend tests; verify UI changes with lint + build (and the running app if needed).

## Frontend (`frontend/src/`)
- React 19 + Vite, plain JSX (TS only for config). Routes and role guards in `App.jsx` (`PrivateRoute roles={[...]}`); keep them in sync with backend `@PreAuthorize`.
- All HTTP goes through `services/api.js` (axios, base URL `http://localhost:8081/api`, JWT from localStorage); add endpoints to the matching `xxxService` object there.
- Pages in `pages/` with a sibling `.css`; reusable UI in `components/ui` and `components/Layout`; design tokens in `styles/tokens.css` (use CSS variables, not hard-coded values). Charts: recharts; PDFs: jspdf.
- Big pages (`ControlMovil.jsx` ~1.6k, `InventarioMovil.jsx` ~1.3k lines): read targeted ranges with grep, not the whole file.

## Conventions
- Commits: `PP1-<n>: <descripción>` (Jira key first).
- Secrets only via env vars; never commit credentials. `application-local.properties` is tracked and currently holds a password/secret: don't add more, and don't print it.

## Token-saving tips
- Use this file instead of re-exploring the tree. Grep for the class/endpoint first, then read only the needed range.
- Run only the affected test class while iterating; full suite once at the end.
