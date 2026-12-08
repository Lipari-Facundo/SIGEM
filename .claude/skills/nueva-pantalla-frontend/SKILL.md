---
name: nueva-pantalla-frontend
description: Crear o ampliar una pantalla del frontend React de SIGEM - página en src/pages, estilos, métodos en services/api.js, ruta protegida por roles en App.jsx y entrada en el Sidebar. Usar cuando se pida "nueva pantalla/página/vista", "agregar al menú", un listado/formulario/filtro nuevo o cambiar qué roles ven una sección.
---

# Nueva pantalla (frontend SIGEM)

Carpeta: `frontend/src`. Tomar como modelo una página parecida: `Moviles.jsx` (CRUD simple), `DepositoCentral.jsx` / `EquiposMedicos.jsx` (tablas con filtros y modales), `DirectorDashboard.jsx` (gráficos con recharts).

## Pasos

1. **API**: confirmar que el endpoint existe en el backend (si no, `/nuevo-endpoint`). Agregar el método en el objeto correspondiente de `src/services/api.js`:
   ```js
   export const xxxService = {
     listar: (params) => api.get('/xxx', { params }),
     crear:  (data)   => api.post('/xxx', data),
   };
   ```
   El cliente `api` ya agrega el `Bearer` token, traduce mensajes de error comunes y redirige a `/login` ante 401. Nunca llamar a `axios`/`fetch` directo desde la página.

2. **Página** `src/pages/<Nombre>.jsx` (+ `<Nombre>.css` si hace falta):
   - Estructura de las páginas actuales: `<div>` raíz con `<Sidebar />` + `<main>` (ver `Moviles.jsx`). Copiar ese esqueleto; `src/components/Layout` existe pero casi no se usa todavía.
   - Reusar `src/components/ui` (`Button`, `Card`, `EmptyState`, `LoadingSkeleton`, `SectionHeader`, `KpiCard`).
   - Colores/espaciados desde variables de `src/styles/tokens.css`, no hex sueltos.
   - Estados: cargando (`LoadingSkeleton`), vacío (`EmptyState`), error (mostrar `err.response?.data?.message`).
   - Usuario y rol actual: `useAuth()` de `src/context/AuthContext.jsx`.
   - Textos visibles en español.

3. **Ruta** en `src/App.jsx`:
   ```jsx
   <Route path="/xxx" element={<PrivateRoute roles={['ADM', 'JEF']}><Xxx /></PrivateRoute>} />
   ```
   Los roles deben coincidir con los del backend (`SecurityConfig` + `@PreAuthorize`). Ocultar en el front no reemplaza la seguridad del back.

4. **Menú** en `src/components/Sidebar.jsx`, arreglo de items:
   ```js
   { path: '/xxx', label: 'Texto', icon: '📦', roles: ['ADM','JEF'], requiresCentralShift: true },
   ```
   `requiresCentralShift: true` muestra el item solo si el JEF tiene guardia central activa (ver lógica del Sidebar).

5. **Verificar**:
   - `npm run build` en `frontend/` (es lo único que valida los `.jsx`; ESLint solo cubre `.ts/.tsx`).
   - `npm run lint`.
   - Probar en el navegador: backend corriendo en :8081 + `npm run dev` en :5173. Para pruebas automatizadas de UI usar el skill `example-skills:webapp-testing`.
   - Para diseño visual de una pantalla nueva, `example-skills:frontend-design`, respetando `tokens.css`.

## Errores comunes

- **Pantalla en blanco al navegar**: la ruta no está en `App.jsx` o cae en el `path="*"` que redirige a `/login`. El catch-all va último.
- **El ítem no aparece en el menú**: el rol no está en `roles` del Sidebar, o `requiresCentralShift` y el usuario no tiene guardia central activa.
- **403 desde la API pero la pantalla se ve**: roles del front y del back no coinciden.
- **CORS en local**: el backend acepta `http://localhost:5173` (`SIGEM_CORS_ORIGINS`). Si cambiás el puerto de Vite, ajustar esa variable.
- **`VITE_API_URL` en prod**: Netlify debe tenerla apuntando a `https://<render>.onrender.com/api`. Las variables `VITE_*` se embeben en build: cambiarlas requiere redeploy.
- **Rutas profundas dan 404 en Netlify**: el redirect SPA de `netlify.toml` no debe borrarse.
- **Bundle >500 kB** (warning de Vite): ya existe; si agregás una librería pesada (gráficos, PDF), importala con `import()` dinámico.
