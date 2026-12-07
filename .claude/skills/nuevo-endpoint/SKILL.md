---
name: nuevo-endpoint
description: Crear o modificar un endpoint REST del backend SIGEM (Spring Boot) de punta a punta - DTO, service con su test, controller, reglas de SecurityConfig y @PreAuthorize, y el método en frontend/src/services/api.js. Usar cuando se pida "agregar un endpoint", "exponer X en la API", "nuevo caso de uso PP1-xx" o cambiar permisos de una ruta /api.
---

# Nuevo endpoint REST (backend SIGEM)

Paquete base: `backend/src/main/java/com/sigem/backend`. Usar un módulo existente parecido como modelo (ej. `MovilController` + `MovilService` para CRUD simple, `EquiposMedicosService` para lógica con movimientos/historial).

## Pasos

1. **Definir el contrato** antes de codear: método HTTP, ruta bajo `/api/<recurso>`, roles (`ENF, JEF, COORD_ENF, DES, ADM, DIR`), body de entrada/salida, códigos de error. Si requiere columnas/tablas nuevas, primero `/nueva-migracion-flyway`.

2. **DTO** en `dto/<Nombre>DTO.java` (o `<Nombre>CreateDTO` para entrada). Clase con campos privados y getters/setters explícitos (no hay Lombok). Si usás Bean Validation (`@NotNull`, `@NotBlank`), poné `@Valid` en el controller: el mensaje sale por `ApiExceptionHandler` como 400.

3. **Test del service primero** en `backend/src/test/java/com/sigem/backend/service/<Service>Test.java`:
   ```java
   @ExtendWith(MockitoExtension.class)
   class XxxServiceTest {
       @Mock private XxxRepository xxxRepository;
       private XxxService service;

       @BeforeEach
       void setUp() { service = new XxxService(xxxRepository /*, ... */); }

       @Test
       void rechazaXxxCuandoYaExiste() { ... }
   }
   ```
   Nombres de test en español describiendo el comportamiento. Cubrir caso feliz + al menos un caso de error (404/409/400).

4. **Service** en `service/`: inyección por constructor, `@Transactional` en métodos que escriben varias tablas. Errores:
   - no existe → `throw new ResourceNotFoundException("Móvil no encontrado con id: " + id)` (404)
   - conflicto de estado/unicidad → `ResourceConflictException` (409)
   - input inválido → `IllegalArgumentException` (400)
   - No usar `RuntimeException` genérica en código nuevo (aunque el código viejo lo haga).

5. **Controller** en `controller/`:
   ```java
   // PP1-xx — Descripción del caso de uso
   @PostMapping("/{id}/accion")
   @PreAuthorize("hasAnyRole('ADM', 'JEF')")
   public ResponseEntity<XxxDTO> accion(@PathVariable Long id, @RequestBody XxxDTO dto) { ... }
   ```
   Usuario logueado: parámetro `@AuthenticationPrincipal Usuario usuario` (ver `NotificacionController`).

6. **SecurityConfig** (`config/SecurityConfig.java`): agregar el `requestMatchers(HttpMethod.X, "/api/...")` con **los mismos roles** que el `@PreAuthorize`, y **antes** de cualquier matcher más general del mismo prefijo (el orden importa: gana el primero que matchea).

7. **Frontend**: agregar el método al `xxxService` correspondiente en `frontend/src/services/api.js` (o crear un objeto nuevo `export const xxxService = {...}`). No usar `axios` directo en las páginas.

8. **Verificar**: `/verificar-cambios`. Como mínimo `./mvnw.cmd -B test -Dtest=XxxServiceTest` y después la suite completa.

## Errores comunes

- **403 inesperado**: el matcher de `SecurityConfig` no coincide con el `@PreAuthorize`, o hay un matcher genérico (`/api/xxx/**`) declarado antes. Revisar orden.
- **Roles con prefijo**: en `hasRole('ADM')` va sin `ROLE_`; `Usuario.getAuthorities()` ya lo agrega.
- **`LazyInitializationException` / JSON infinito** al devolver entidades: devolver un DTO en vez de la entidad JPA cuando tiene relaciones.
- **El test de contexto (`BackendApplicationTests`) falla** después de agregar un bean: suele ser una dependencia circular o un bean con `@Profile` mal puesto. `spring.main.allow-circular-references=true` existe por deuda vieja; no agregar ciclos nuevos.
- **Hibernate `validate` falla al arrancar** contra Postgres: la entidad tiene un campo que la migración no creó. Falta la migración.
- **Mensajes en inglés** llegan al usuario: los de validación conviene escribirlos en español en la anotación (`@NotBlank(message = "El nombre es obligatorio")`).
