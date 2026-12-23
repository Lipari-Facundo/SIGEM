package com.sigem.backend.service;

import com.sigem.backend.repository.ControlMovilRepository;

import com.sigem.backend.exception.ResourceConflictException;
import com.sigem.backend.model.EstadoIncidente;
import com.sigem.backend.model.Guardia;
import com.sigem.backend.model.GuardiaEstado;
import com.sigem.backend.model.TipoGuardia;
import com.sigem.backend.model.Incidente;
import com.sigem.backend.model.IncidenteHistorialAsignacion;
import com.sigem.backend.model.TipoDesasignacion;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.GuardiaRepository;
import com.sigem.backend.repository.IncidenteHistorialAsignacionRepository;
import com.sigem.backend.repository.IncidenteRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class IncidenteServiceTest {

    @Test
    void sinGuardiaActivaEnUnMovilAceptarNoExigeControl() {
        IncidenteRepository incidenteRepository = mock(IncidenteRepository.class);
        GuardiaRepository guardiaRepository = mock(GuardiaRepository.class);
        NotificacionService notificacionService = mock(NotificacionService.class);
        IncidenteHistorialAsignacionRepository historialRepository =
                mock(IncidenteHistorialAsignacionRepository.class);
        IncidenteService service = new IncidenteService(
                incidenteRepository, guardiaRepository, notificacionService, historialRepository,
                mock(ControlMovilRepository.class));
        Usuario enfermero = new Usuario();
        enfermero.setUsername("enfermero-1");
        Incidente incidente = new Incidente();
        incidente.setEstado(EstadoIncidente.PENDIENTE);

        when(incidenteRepository.findByIdAndAsignadoAUsername(31L, "enfermero-1"))
                .thenReturn(Optional.of(incidente));
        when(incidenteRepository.save(incidente)).thenReturn(incidente);

        Incidente actualizado = service.actualizarEstado(31L, enfermero, "EN_PROCESO");

        assertSame(incidente, actualizado);
        assertEquals(EstadoIncidente.EN_PROCESO, actualizado.getEstado());
        verify(incidenteRepository).findByIdAndAsignadoAUsername(31L, "enfermero-1");
        verify(incidenteRepository).save(incidente);
        verifyNoInteractions(notificacionService, historialRepository);
    }

    private Guardia guardiaDeMovil(GuardiaRepository guardias, String motivoExcepcion) {
        Guardia guardia = new Guardia();
        guardia.setId(9L);
        guardia.setTipoGuardia(TipoGuardia.MOVIL);
        guardia.setMotivoExcepcionControl(motivoExcepcion);
        when(guardias.findByEnfermeroUsernameAndEstado("enfermero-1", GuardiaEstado.ACTIVA)).thenReturn(Optional.of(guardia));
        return guardia;
    }

    @Test
    void conGuardiaEnMovilNoSePuedeAceptarSinControlNiExcepcion() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        GuardiaRepository guardias = mock(GuardiaRepository.class);
        ControlMovilRepository controles = mock(ControlMovilRepository.class);
        IncidenteService service = new IncidenteService(repo, guardias, mock(NotificacionService.class),
                mock(IncidenteHistorialAsignacionRepository.class), controles);
        Incidente incidente = incidenteEn(EstadoIncidente.PENDIENTE, repo);
        guardiaDeMovil(guardias, null);

        assertThrows(ResourceConflictException.class, () -> service.actualizarEstado(40L, enfermero(), "EN_PROCESO"));
        assertEquals(EstadoIncidente.PENDIENTE, incidente.getEstado());
    }

    @Test
    void conExcepcionGuardadaSePuedeAceptarYAlFinalizarLaExcepcionSeConsume() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        GuardiaRepository guardias = mock(GuardiaRepository.class);
        IncidenteService service = new IncidenteService(repo, guardias, mock(NotificacionService.class),
                mock(IncidenteHistorialAsignacionRepository.class), mock(ControlMovilRepository.class));
        Incidente incidente = incidenteEn(EstadoIncidente.PENDIENTE, repo);
        Guardia guardia = guardiaDeMovil(guardias, "Salida urgente sin tiempo para el control");
        when(repo.save(incidente)).thenReturn(incidente);

        service.actualizarEstado(40L, enfermero(), "EN_PROCESO");
        assertEquals(EstadoIncidente.EN_PROCESO, incidente.getEstado());
        assertEquals(40L, guardia.getIncidenteExcepcionId());
        assertEquals("Salida urgente sin tiempo para el control", incidente.getMotivoExcepcionControl());

        when(guardias.findByIncidenteExcepcionId(40L)).thenReturn(Optional.of(guardia));
        incidente.setFechaLlegadaLugar(java.time.LocalDateTime.now());
        service.actualizarEstado(40L, enfermero(), "FINALIZADO");
        assertEquals(EstadoIncidente.FINALIZADO, incidente.getEstado());
        assertNull(guardia.getMotivoExcepcionControl());
        assertNull(guardia.getIncidenteExcepcionId());
        assertEquals("Salida urgente sin tiempo para el control", incidente.getMotivoExcepcionControl());
    }

    @Test
    void laExcepcionYaUsadaNoPermiteAceptarOtroIncidente() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        GuardiaRepository guardias = mock(GuardiaRepository.class);
        IncidenteService service = new IncidenteService(repo, guardias, mock(NotificacionService.class),
                mock(IncidenteHistorialAsignacionRepository.class), mock(ControlMovilRepository.class));
        Incidente otro = incidenteEn(EstadoIncidente.PENDIENTE, repo);
        Guardia guardia = guardiaDeMovil(guardias, "Salida urgente");
        guardia.setIncidenteExcepcionId(39L);

        assertThrows(ResourceConflictException.class, () -> service.actualizarEstado(40L, enfermero(), "EN_PROCESO"));
        assertEquals(EstadoIncidente.PENDIENTE, otro.getEstado());
    }

    @Test
    void cancelarElIncidenteQueUsoLaExcepcionLaDaPorUsada() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        GuardiaRepository guardias = mock(GuardiaRepository.class);
        IncidenteService service = new IncidenteService(repo, guardias, mock(NotificacionService.class),
                mock(IncidenteHistorialAsignacionRepository.class), mock(ControlMovilRepository.class));
        Incidente incidente = new Incidente();
        incidente.setId(40L);
        incidente.setEstado(EstadoIncidente.EN_PROCESO);
        Guardia guardia = new Guardia();
        guardia.setMotivoExcepcionControl("Salida urgente");
        guardia.setIncidenteExcepcionId(40L);
        when(repo.findById(40L)).thenReturn(Optional.of(incidente));
        when(repo.save(incidente)).thenReturn(incidente);
        when(guardias.findByIncidenteExcepcionId(40L)).thenReturn(Optional.of(guardia));

        service.cancelarIncidente(40L, "Paciente trasladado por sus medios");

        assertNull(guardia.getMotivoExcepcionControl());
        assertNull(guardia.getIncidenteExcepcionId());
    }

    @Test
    void conElControlHechoSePuedeAceptarSinExcepcion() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        GuardiaRepository guardias = mock(GuardiaRepository.class);
        ControlMovilRepository controles = mock(ControlMovilRepository.class);
        IncidenteService service = new IncidenteService(repo, guardias, mock(NotificacionService.class),
                mock(IncidenteHistorialAsignacionRepository.class), controles);
        Incidente incidente = incidenteEn(EstadoIncidente.PENDIENTE, repo);
        guardiaDeMovil(guardias, null);
        when(controles.existsByGuardia_IdAndEnfermero_Id(9L, null)).thenReturn(true);
        when(repo.save(incidente)).thenReturn(incidente);

        service.actualizarEstado(40L, enfermero(), "EN_PROCESO");

        assertEquals(EstadoIncidente.EN_PROCESO, incidente.getEstado());
    }

    private Incidente incidenteEn(EstadoIncidente estado, IncidenteRepository repo) {
        Incidente incidente = new Incidente();
        incidente.setId(40L);
        incidente.setEstado(estado);
        when(repo.findByIdAndAsignadoAUsername(40L, "enfermero-1")).thenReturn(Optional.of(incidente));
        return incidente;
    }

    private IncidenteService serviceCon(IncidenteRepository repo) {
        return new IncidenteService(repo, mock(GuardiaRepository.class), mock(NotificacionService.class),
                mock(IncidenteHistorialAsignacionRepository.class), mock(ControlMovilRepository.class));
    }

    private Usuario enfermero() {
        Usuario enfermero = new Usuario();
        enfermero.setUsername("enfermero-1");
        return enfermero;
    }

    @Test
    void noSePuedeFinalizarUnIncidenteQueTodaviaNoFueAceptado() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        incidenteEn(EstadoIncidente.PENDIENTE, repo);

        assertThrows(com.sigem.backend.exception.ResourceConflictException.class,
                () -> serviceCon(repo).actualizarEstado(40L, enfermero(), "FINALIZADO"));
        verify(repo, org.mockito.Mockito.never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void unIncidenteCanceladoNoPuedeVolverAEnProceso() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        incidenteEn(EstadoIncidente.CANCELADO, repo);

        assertThrows(com.sigem.backend.exception.ResourceConflictException.class,
                () -> serviceCon(repo).actualizarEstado(40L, enfermero(), "EN_PROCESO"));
    }

    @Test
    void noSePuedeFinalizarUnIncidenteSinMarcarLaLlegadaAlLugar() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        Incidente incidente = incidenteEn(EstadoIncidente.EN_PROCESO, repo);

        var error = assertThrows(com.sigem.backend.exception.ResourceConflictException.class,
                () -> serviceCon(repo).actualizarEstado(40L, enfermero(), "FINALIZADO"));

        assertEquals("Marcá la llegada al lugar antes de finalizar el incidente", error.getMessage());
        assertEquals(EstadoIncidente.EN_PROCESO, incidente.getEstado());
        assertNull(incidente.getFechaCierre());
        verify(repo, org.mockito.Mockito.never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void finalizarDespuesDeLaLlegadaRegistraLaFechaDeCierre() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        Incidente incidente = incidenteEn(EstadoIncidente.EN_PROCESO, repo);
        incidente.setFechaLlegadaLugar(java.time.LocalDateTime.now());
        when(repo.save(incidente)).thenReturn(incidente);

        serviceCon(repo).actualizarEstado(40L, enfermero(), "FINALIZADO");

        assertEquals(EstadoIncidente.FINALIZADO, incidente.getEstado());
        org.junit.jupiter.api.Assertions.assertNotNull(incidente.getFechaCierre());
    }

    @Test
    void unEstadoDesconocidoEsUnErrorDeValidacion() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        incidenteEn(EstadoIncidente.PENDIENTE, repo);

        assertThrows(IllegalArgumentException.class,
                () -> serviceCon(repo).actualizarEstado(40L, enfermero(), "VOLANDO"));
    }

    @Test
    void alIniciarGuardiaElEnfermeroNoVeIncidentesActivosDeGuardiasAnteriores() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        GuardiaRepository guardias = mock(GuardiaRepository.class);
        IncidenteService service = new IncidenteService(repo, guardias, mock(NotificacionService.class),
                mock(IncidenteHistorialAsignacionRepository.class), mock(ControlMovilRepository.class));
        java.time.LocalDateTime inicio = java.time.LocalDateTime.of(2026, 12, 7, 10, 0);
        com.sigem.backend.model.Guardia guardia = new com.sigem.backend.model.Guardia();
        guardia.setFechaInicio(inicio);
        when(guardias.findByEnfermeroUsernameAndEstado("enfermero-1", com.sigem.backend.model.GuardiaEstado.ACTIVA))
                .thenReturn(Optional.of(guardia));

        Incidente viejoActivo = new Incidente();
        viejoActivo.setEstado(EstadoIncidente.EN_PROCESO);
        viejoActivo.setFechaAsignacion(inicio.minusDays(40));
        Incidente viejoCerrado = new Incidente();
        viejoCerrado.setEstado(EstadoIncidente.FINALIZADO);
        viejoCerrado.setFechaAsignacion(inicio.minusDays(40));
        Incidente nuevo = new Incidente();
        nuevo.setEstado(EstadoIncidente.PENDIENTE);
        nuevo.setFechaAsignacion(inicio.plusMinutes(30));
        when(repo.findByAsignadoAUsernameOrderByFechaAsignacionDesc("enfermero-1"))
                .thenReturn(java.util.List.of(nuevo, viejoActivo, viejoCerrado));

        assertEquals(java.util.List.of(nuevo, viejoCerrado), service.listarAsignados(enfermero()));
    }

    private com.sigem.backend.dto.IncidenteEdicionDTO edicion() {
        com.sigem.backend.dto.IncidenteEdicionDTO dto = new com.sigem.backend.dto.IncidenteEdicionDTO();
        dto.setTitulo("Caída en vía pública");
        dto.setUbicacion("Av. Colón 1200");
        dto.setMotivo("Traumatismo");
        dto.setPacienteDni("30111222");
        dto.setPrioridad(com.sigem.backend.model.PrioridadIncidente.ALTA);
        return dto;
    }

    @Test
    void editarActualizaLosDatosDeUnIncidenteAbiertoSinTocarSuAsignacion() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        Incidente incidente = new Incidente();
        incidente.setEstado(EstadoIncidente.PENDIENTE);
        incidente.setUbicacion("Vieja");
        Usuario enfermero = enfermero();
        incidente.setAsignadoA(enfermero);
        when(repo.findById(50L)).thenReturn(Optional.of(incidente));
        when(repo.save(incidente)).thenReturn(incidente);

        Incidente editado = serviceCon(repo).editar(50L, edicion());

        assertEquals("Av. Colón 1200", editado.getUbicacion());
        assertEquals(com.sigem.backend.model.PrioridadIncidente.ALTA, editado.getPrioridad());
        assertSame(enfermero, editado.getAsignadoA());
        assertEquals(EstadoIncidente.PENDIENTE, editado.getEstado());
    }

    @Test
    void unIncidenteFinalizadoNoSePuedeEditar() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        Incidente incidente = new Incidente();
        incidente.setEstado(EstadoIncidente.FINALIZADO);
        when(repo.findById(51L)).thenReturn(Optional.of(incidente));

        assertThrows(com.sigem.backend.exception.ResourceConflictException.class,
                () -> serviceCon(repo).editar(51L, edicion()));
    }

    @Test
    void elSeguimientoIncluyeLosIncidentesDeTodosLosDespachadores() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        Incidente deOtro = new Incidente();
        when(repo.listarParaSeguimiento()).thenReturn(java.util.List.of(deOtro));

        assertEquals(java.util.List.of(deOtro), serviceCon(repo).listarSeguimiento());
    }

    @Test
    void editarSinTituloConservaElTituloQueYaTenia() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        Incidente incidente = new Incidente();
        incidente.setEstado(EstadoIncidente.PENDIENTE);
        incidente.setTitulo("Paro cardíaco");
        when(repo.findById(52L)).thenReturn(Optional.of(incidente));
        when(repo.save(incidente)).thenReturn(incidente);
        com.sigem.backend.dto.IncidenteEdicionDTO dto = edicion();
        dto.setTitulo(null);

        assertEquals("Paro cardíaco", serviceCon(repo).editar(52L, dto).getTitulo());
    }

    @Test
    void losPendientesDeReasignacionMuestranElMotivoDeLaUltimaDevolucionAunqueSeaPorFinDeTurno() {
        IncidenteRepository incidenteRepository = mock(IncidenteRepository.class);
        IncidenteHistorialAsignacionRepository historialRepository =
                mock(IncidenteHistorialAsignacionRepository.class);
        IncidenteService service = new IncidenteService(
                incidenteRepository, mock(GuardiaRepository.class), mock(NotificacionService.class),
                historialRepository, mock(ControlMovilRepository.class));
        Incidente incidente = new Incidente();
        incidente.setId(12L);
        IncidenteHistorialAsignacion finTurno = new IncidenteHistorialAsignacion();
        finTurno.setTipo(TipoDesasignacion.FIN_DE_TURNO);
        finTurno.setMotivo("Terminó el turno 7-19 sin que se aceptara el incidente");
        IncidenteHistorialAsignacion rechazoViejo = new IncidenteHistorialAsignacion();
        rechazoViejo.setTipo(TipoDesasignacion.RECHAZO);
        rechazoViejo.setMotivo("sin combustible");
        when(incidenteRepository.findByEstadoOrderByFechaAsignacionAsc(EstadoIncidente.PENDIENTE_REASIGNACION))
                .thenReturn(List.of(incidente));
        when(historialRepository.findByIncidenteIdOrderByFechaDesc(12L)).thenReturn(List.of(finTurno, rechazoViejo));

        Incidente resultado = service.listarPendientesReasignacion().get(0);

        assertEquals("FIN_DE_TURNO", resultado.getTipoUltimaDevolucion());
        assertEquals("Terminó el turno 7-19 sin que se aceptara el incidente", resultado.getMotivoUltimoRechazo());
    }

    // ─── Guardia del Despachador ───

    private static Usuario despachador() {
        Usuario des = new Usuario();
        des.setUsername("des1");
        des.setRol(com.sigem.backend.model.Rol.DES);
        return des;
    }

    private static com.sigem.backend.dto.IncidenteCreateDTO pedidoAlta() {
        com.sigem.backend.dto.IncidenteCreateDTO dto = new com.sigem.backend.dto.IncidenteCreateDTO();
        dto.setGuardiaId(50L);
        dto.setUbicacion("Calle 1");
        dto.setMotivo("Dolor torácico");
        dto.setPrioridad(com.sigem.backend.model.PrioridadIncidente.ALTA);
        return dto;
    }

    @Test
    void sinGuardiaDeDespachoActivaNoSeRegistraUnIncidente() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        GuardiaRepository guardias = mock(GuardiaRepository.class);
        IncidenteService service = new IncidenteService(repo, guardias, mock(NotificacionService.class),
                mock(IncidenteHistorialAsignacionRepository.class), mock(ControlMovilRepository.class));
        when(guardias.findByEnfermeroUsernameAndEstadoAndTipoGuardia("des1", GuardiaEstado.ACTIVA, TipoGuardia.DESPACHO))
                .thenReturn(Optional.empty());

        assertThrows(ResourceConflictException.class, () -> service.crearIncidente(pedidoAlta(), despachador()));
        verify(repo, org.mockito.Mockito.never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void elIncidenteQuedaAsociadoALaGuardiaDeDespachoDeQuienLoRegistro() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        GuardiaRepository guardias = mock(GuardiaRepository.class);
        IncidenteService service = new IncidenteService(repo, guardias, mock(NotificacionService.class),
                mock(IncidenteHistorialAsignacionRepository.class), mock(ControlMovilRepository.class));
        Guardia despacho = new Guardia();
        despacho.setId(77L);
        despacho.setTipoGuardia(TipoGuardia.DESPACHO);
        when(guardias.findByEnfermeroUsernameAndEstadoAndTipoGuardia("des1", GuardiaEstado.ACTIVA, TipoGuardia.DESPACHO))
                .thenReturn(Optional.of(despacho));
        Usuario enfermera = new Usuario();
        enfermera.setId(9L);
        enfermera.setNombre("Ana");
        enfermera.setApellido("Paz");
        Guardia movil = new Guardia();
        movil.setId(50L);
        movil.setEnfermero(enfermera);
        movil.setTipoGuardia(TipoGuardia.MOVIL);
        movil.setFechaFinProgramada(java.time.LocalDateTime.now().plusHours(5));
        when(guardias.findByIdAndEstadoAndTipoGuardia(50L, GuardiaEstado.ACTIVA, TipoGuardia.MOVIL)).thenReturn(Optional.of(movil));
        when(repo.save(org.mockito.ArgumentMatchers.any(Incidente.class))).thenAnswer(inv -> inv.getArgument(0));

        Incidente creado = service.crearIncidente(pedidoAlta(), despachador());

        assertSame(despacho, creado.getGuardiaDespacho());
        assertEquals(77L, creado.getGuardiaDespachoId());
    }

    // ─── Avisos entre roles cuando cambia un incidente ───

    private static Usuario persona(long id, String username, String nombre, String apellido) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setUsername(username);
        u.setNombre(nombre);
        u.setApellido(apellido);
        return u;
    }

    private static Incidente incidenteAsignado(EstadoIncidente estado) {
        Incidente i = new Incidente();
        i.setId(40L);
        i.setNumeroIncidente(12L);
        i.setEstado(estado);
        i.setUbicacion("Calle 1");
        i.setMotivo("Dolor torácico");
        i.setPrioridad(com.sigem.backend.model.PrioridadIncidente.MEDIA);
        i.setAsignadoA(persona(9L, "enfermero-1", "Ana", "Paz"));
        i.setCreadoPor(persona(21L, "des1", "Paula", "Domínguez"));
        return i;
    }

    @Test
    void siElDespachadorEditaUnIncidenteAsignadoSeAvisaAlEnfermeroConLoQueCambio() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        NotificacionService notificaciones = mock(NotificacionService.class);
        IncidenteService service = new IncidenteService(repo, mock(GuardiaRepository.class), notificaciones,
                mock(IncidenteHistorialAsignacionRepository.class), mock(ControlMovilRepository.class));
        Incidente incidente = incidenteAsignado(EstadoIncidente.PENDIENTE);
        when(repo.findById(40L)).thenReturn(Optional.of(incidente));
        when(repo.save(incidente)).thenReturn(incidente);
        com.sigem.backend.dto.IncidenteEdicionDTO dto = new com.sigem.backend.dto.IncidenteEdicionDTO();
        dto.setUbicacion("Calle 2");
        dto.setMotivo("Dolor torácico");
        dto.setPrioridad(com.sigem.backend.model.PrioridadIncidente.ALTA);

        service.editar(40L, dto);

        // El aviso reemplaza a los anteriores del incidente y trae los datos actuales, no solo qué cambió
        verify(notificaciones).crearNotificacionReemplazando(org.mockito.ArgumentMatchers.eq(incidente.getAsignadoA()),
                org.mockito.ArgumentMatchers.eq(incidente),
                org.mockito.ArgumentMatchers.eq(com.sigem.backend.model.TipoNotificacion.INCIDENTE_MODIFICADO),
                org.mockito.ArgumentMatchers.<String>argThat(m -> m.contains("#12")
                        && m.contains("cambió la prioridad, la ubicación")
                        && m.contains("Prioridad alta") && m.contains("Ubicación: Calle 2")
                        && m.contains("Motivo: Dolor torácico")));
    }

    @Test
    void editarSinCambiosNoAvisaAlEnfermero() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        NotificacionService notificaciones = mock(NotificacionService.class);
        IncidenteService service = new IncidenteService(repo, mock(GuardiaRepository.class), notificaciones,
                mock(IncidenteHistorialAsignacionRepository.class), mock(ControlMovilRepository.class));
        Incidente incidente = incidenteAsignado(EstadoIncidente.PENDIENTE);
        when(repo.findById(40L)).thenReturn(Optional.of(incidente));
        when(repo.save(incidente)).thenReturn(incidente);
        com.sigem.backend.dto.IncidenteEdicionDTO dto = new com.sigem.backend.dto.IncidenteEdicionDTO();
        dto.setUbicacion("Calle 1");
        dto.setMotivo("Dolor torácico");
        dto.setPrioridad(com.sigem.backend.model.PrioridadIncidente.MEDIA);

        service.editar(40L, dto);

        verifyNoInteractions(notificaciones);
    }

    @Test
    void aceptarYFinalizarUnIncidenteAvisanAlDespachadorQueLoRegistro() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        NotificacionService notificaciones = mock(NotificacionService.class);
        IncidenteService service = new IncidenteService(repo, mock(GuardiaRepository.class), notificaciones,
                mock(IncidenteHistorialAsignacionRepository.class), mock(ControlMovilRepository.class));
        Incidente incidente = incidenteAsignado(EstadoIncidente.PENDIENTE);
        when(repo.findByIdAndAsignadoAUsername(40L, "enfermero-1")).thenReturn(Optional.of(incidente));
        when(repo.save(incidente)).thenReturn(incidente);

        service.actualizarEstado(40L, incidente.getAsignadoA(), "EN_PROCESO");
        incidente.setFechaLlegadaLugar(java.time.LocalDateTime.now());
        service.actualizarEstado(40L, incidente.getAsignadoA(), "FINALIZADO");

        verify(notificaciones).crearNotificacionReemplazando(org.mockito.ArgumentMatchers.eq(incidente.getCreadoPor()),
                org.mockito.ArgumentMatchers.eq(incidente),
                org.mockito.ArgumentMatchers.eq(com.sigem.backend.model.TipoNotificacion.INCIDENTE_ACEPTADO),
                org.mockito.ArgumentMatchers.contains("Ana Paz aceptó el incidente #12"));
        verify(notificaciones).crearNotificacionReemplazando(org.mockito.ArgumentMatchers.eq(incidente.getCreadoPor()),
                org.mockito.ArgumentMatchers.eq(incidente),
                org.mockito.ArgumentMatchers.eq(com.sigem.backend.model.TipoNotificacion.INCIDENTE_FINALIZADO),
                org.mockito.ArgumentMatchers.contains("Ana Paz finalizó el incidente #12"));
    }

    @Test
    void laLlegadaAlLugarAvisaAlDespachador() {
        IncidenteRepository repo = mock(IncidenteRepository.class);
        NotificacionService notificaciones = mock(NotificacionService.class);
        IncidenteService service = new IncidenteService(repo, mock(GuardiaRepository.class), notificaciones,
                mock(IncidenteHistorialAsignacionRepository.class), mock(ControlMovilRepository.class));
        Incidente incidente = incidenteAsignado(EstadoIncidente.EN_PROCESO);
        when(repo.findById(40L)).thenReturn(Optional.of(incidente));
        when(repo.save(incidente)).thenReturn(incidente);

        service.marcarLlegada(40L, incidente.getAsignadoA());

        verify(notificaciones).crearNotificacionReemplazando(org.mockito.ArgumentMatchers.eq(incidente.getCreadoPor()),
                org.mockito.ArgumentMatchers.eq(incidente),
                org.mockito.ArgumentMatchers.eq(com.sigem.backend.model.TipoNotificacion.INCIDENTE_LLEGADA),
                org.mockito.ArgumentMatchers.contains("Ana Paz llegó al lugar del incidente #12"));
    }
}
