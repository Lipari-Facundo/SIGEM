package com.sigem.backend.service;

import com.sigem.backend.dto.GuardiaDTO;
import com.sigem.backend.exception.ResourceConflictException;
import com.sigem.backend.model.EstadoIncidente;
import com.sigem.backend.model.EstadoMovil;
import com.sigem.backend.model.Guardia;
import com.sigem.backend.model.GuardiaEstado;
import com.sigem.backend.model.Incidente;
import com.sigem.backend.model.Movil;
import com.sigem.backend.model.Rol;
import com.sigem.backend.model.TipoGuardia;
import com.sigem.backend.model.TipoNotificacion;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.GuardiaRepository;
import com.sigem.backend.repository.IncidenteHistorialAsignacionRepository;
import com.sigem.backend.repository.IncidenteRepository;
import com.sigem.backend.repository.UsuarioRepository;
import com.sigem.backend.model.IncidenteHistorialAsignacion;
import com.sigem.backend.model.TipoDesasignacion;
import com.sigem.backend.repository.MovilRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GuardiaServiceTest {

    /** 2026-12-07 10:00 en Argentina (UTC-3). */
    private static final Instant AHORA = Instant.parse("2026-12-07T13:00:00Z");
    private static final LocalDateTime AHORA_UTC = LocalDateTime.ofInstant(AHORA, ZoneOffset.UTC);

    @Mock private GuardiaRepository guardiaRepository;
    @Mock private MovilRepository movilRepository;
    @Mock private IncidenteRepository incidenteRepository;
    @Mock private NotificacionService notificacionService;
    @Mock private IncidenteHistorialAsignacionRepository historialRepository;
    @Mock private UsuarioRepository usuarioRepository;

    private GuardiaService service;
    private Usuario enfermero;
    private Movil movil;

    @BeforeEach
    void setUp() {
        service = crearServicio(AHORA);
        enfermero = new Usuario();
        enfermero.setId(9L);
        enfermero.setUsername("enf1");
        enfermero.setRol(Rol.ENF);
        movil = new Movil();
        movil.setId(1L);
        movil.setEstadoMovil(EstadoMovil.OPERATIVO);
        lenient().when(guardiaRepository.save(any(Guardia.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(movilRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(movil));
    }

    private GuardiaService crearServicio(Instant ahora) {
        return new GuardiaService(guardiaRepository, movilRepository, incidenteRepository,
                notificacionService, historialRepository, usuarioRepository, Clock.fixed(ahora, ZoneOffset.UTC));
    }

    private GuardiaDTO pedido(String turno) {
        GuardiaDTO dto = new GuardiaDTO();
        dto.setMovilId(1L);
        dto.setTurno(turno);
        return dto;
    }

    private Guardia guardiaActiva(LocalDateTime finProgramada) {
        Guardia g = new Guardia();
        g.setId(50L);
        g.setEnfermero(enfermero);
        g.setMovil(movil);
        g.setTipoGuardia(TipoGuardia.MOVIL);
        g.setTurno("7-19");
        g.setFechaInicio(finProgramada.minusHours(12));
        g.setFechaFinProgramada(finProgramada);
        g.setEstado(GuardiaEstado.ACTIVA);
        return g;
    }

    private Incidente incidenteActivo(long numero) {
        Incidente i = new Incidente();
        i.setNumeroIncidente(numero);
        i.setEstado(EstadoIncidente.EN_PROCESO);
        return i;
    }

    @Test
    void iniciarGuardiaGuardaElFinProgramadoDelTurnoEnUtc() {
        Guardia guardia = service.iniciarGuardia(enfermero, pedido("7-19"));

        assertEquals(GuardiaEstado.ACTIVA, guardia.getEstado());
        assertEquals(AHORA_UTC, guardia.getFechaInicio());
        // 19:00 en Argentina = 22:00 UTC
        assertEquals(LocalDateTime.of(2026, 12, 7, 22, 0), guardia.getFechaFinProgramada());
    }

    @Test
    void noSePuedeIniciarUnaSegundaGuardiaActiva() {
        when(guardiaRepository.existsByEnfermeroUsernameAndEstado("enf1", GuardiaEstado.ACTIVA)).thenReturn(true);

        assertThrows(ResourceConflictException.class, () -> service.iniciarGuardia(enfermero, pedido("7-19")));
        verify(guardiaRepository, never()).save(any());
    }

    @Test
    void noSePuedeIniciarUnTurnoFueraDeSuHorario() {
        // A las 10:00 el turno de noche 19-7 todavía no se puede iniciar (recién desde las 18:00)
        ResourceConflictException ex = assertThrows(ResourceConflictException.class,
                () -> service.iniciarGuardia(enfermero, pedido("19-7")));

        assertTrue(ex.getMessage().contains("18:00"), ex.getMessage());
    }

    @Test
    void elTurnoNocturnoIniciadoDeMadrugadaTerminaEseMismoDiaALas7() {
        // 02:00 del 7/12 en Argentina: el turno 19-7 vigente empezó el 6/12 a las 19:00
        service = crearServicio(Instant.parse("2026-12-07T05:00:00Z"));

        Guardia guardia = service.iniciarGuardia(enfermero, pedido("19-7"));

        assertEquals(LocalDateTime.of(2026, 12, 7, 10, 0), guardia.getFechaFinProgramada());
    }

    @Test
    void seRechazaUnTurnoQueNoEstaEnElCatalogo() {
        assertThrows(IllegalArgumentException.class, () -> service.iniciarGuardia(enfermero, pedido("Tarde (14-22)")));
    }

    @Test
    void noSePuedeIniciarGuardiaEnUnMovilQueNoEstaOperativo() {
        movil.setEstadoMovil(EstadoMovil.EN_MANTENIMIENTO);

        assertThrows(ResourceConflictException.class, () -> service.iniciarGuardia(enfermero, pedido("7-19")));
    }

    @Test
    void noSePuedeIniciarGuardiaEnUnMovilQueYaTieneOtraGuardiaActiva() {
        when(guardiaRepository.existsByMovilIdAndEstado(1L, GuardiaEstado.ACTIVA)).thenReturn(true);

        assertThrows(ResourceConflictException.class, () -> service.iniciarGuardia(enfermero, pedido("7-19")));
    }

    @Test
    void noSePuedeFinalizarLaGuardiaConIncidentesActivos() {
        Guardia guardia = guardiaActiva(AHORA_UTC.plusHours(5));
        when(guardiaRepository.findByIdAndEnfermeroUsername(50L, "enf1")).thenReturn(Optional.of(guardia));
        when(incidenteRepository.findByAsignadoAIdAndEstadoIn(eq(9L), anyList()))
                .thenReturn(List.of(incidenteActivo(12), incidenteActivo(15)));

        ResourceConflictException ex = assertThrows(ResourceConflictException.class,
                () -> service.finalizarGuardia(50L, enfermero));

        assertTrue(ex.getMessage().contains("#12"), ex.getMessage());
        assertEquals(GuardiaEstado.ACTIVA, guardia.getEstado());
    }

    @Test
    void finalizarSinIncidentesActivosCierraLaGuardia() {
        Guardia guardia = guardiaActiva(AHORA_UTC.plusHours(5));
        when(guardiaRepository.findByIdAndEnfermeroUsername(50L, "enf1")).thenReturn(Optional.of(guardia));
        when(incidenteRepository.findByAsignadoAIdAndEstadoIn(eq(9L), anyList())).thenReturn(List.of());

        Guardia cerrada = service.finalizarGuardia(50L, enfermero);

        assertEquals(GuardiaEstado.FINALIZADA, cerrada.getEstado());
        assertEquals(AHORA_UTC, cerrada.getFechaFin());
        assertFalse(cerrada.isCierreAutomatico());
    }

    @Test
    void elCierreAutomaticoFinalizaLasGuardiasVencidasYAvisaAlEnfermero() {
        Guardia vencida = guardiaActiva(AHORA_UTC.minusMinutes(1));
        when(guardiaRepository.findByEstadoAndFechaFinProgramadaLessThanEqual(GuardiaEstado.ACTIVA, AHORA_UTC))
                .thenReturn(List.of(vencida));
        when(incidenteRepository.findByAsignadoAIdAndEstadoIn(eq(9L), anyList())).thenReturn(List.of());

        int cerradas = service.cerrarGuardiasVencidas();

        assertEquals(1, cerradas);
        assertEquals(GuardiaEstado.FINALIZADA, vencida.getEstado());
        assertTrue(vencida.isCierreAutomatico());
        assertEquals(AHORA_UTC.minusMinutes(1), vencida.getFechaFin());
        verify(notificacionService).crearNotificacion(eq(enfermero), isNull(),
                eq(TipoNotificacion.GUARDIA_CERRADA_AUTOMATICAMENTE), contains("terminó el turno"));
    }

    @Test
    void conIncidentesActivosLaGuardiaVencidaSeExtiendeYSeAvisaUnaSolaVez() {
        Guardia vencida = guardiaActiva(AHORA_UTC.minusMinutes(1));
        when(guardiaRepository.findByEstadoAndFechaFinProgramadaLessThanEqual(GuardiaEstado.ACTIVA, AHORA_UTC))
                .thenReturn(List.of(vencida));
        when(incidenteRepository.findByAsignadoAIdAndEstadoIn(eq(9L), anyList()))
                .thenReturn(List.of(incidenteActivo(12)));

        assertEquals(0, service.cerrarGuardiasVencidas());
        assertEquals(0, service.cerrarGuardiasVencidas());

        assertEquals(GuardiaEstado.ACTIVA, vencida.getEstado());
        assertTrue(vencida.isTurnoExcedido());
        verify(notificacionService, org.mockito.Mockito.times(1)).crearNotificacion(eq(enfermero), isNull(),
                eq(TipoNotificacion.GUARDIA_TURNO_EXCEDIDO), any());
    }

    @Test
    void alTerminarElTurnoConUnIncidenteSinAceptarLaGuardiaSeCierraYElIncidenteVuelveAlDespachador() {
        Guardia vencida = guardiaActiva(AHORA_UTC.minusMinutes(1));
        Usuario despachador = new Usuario();
        despachador.setId(3L);
        despachador.setRol(Rol.DES);
        Incidente pendiente = incidenteActivo(21);
        pendiente.setEstado(EstadoIncidente.PENDIENTE);
        pendiente.setAsignadoA(enfermero);
        pendiente.setMovil(movil);
        pendiente.setCreadoPor(despachador);
        when(guardiaRepository.findByEstadoAndFechaFinProgramadaLessThanEqual(GuardiaEstado.ACTIVA, AHORA_UTC))
                .thenReturn(List.of(vencida));
        when(incidenteRepository.findByAsignadoAIdAndEstadoIn(eq(9L), anyList())).thenReturn(List.of(pendiente));
        when(usuarioRepository.findByRolOrderByApellidoAscNombreAsc(Rol.DES)).thenReturn(List.of(despachador));

        assertEquals(1, service.cerrarGuardiasVencidas());

        assertEquals(GuardiaEstado.FINALIZADA, vencida.getEstado());
        assertEquals(EstadoIncidente.PENDIENTE_REASIGNACION, pendiente.getEstado());
        assertEquals(null, pendiente.getAsignadoA());
        verify(historialRepository).save(org.mockito.ArgumentMatchers.argThat(
                (IncidenteHistorialAsignacion h) -> h.getTipo() == TipoDesasignacion.FIN_DE_TURNO));
        verify(notificacionService).crearNotificacion(eq(despachador), eq(pendiente),
                eq(TipoNotificacion.INCIDENTE_DEVUELTO_FIN_TURNO), contains("terminó el turno"));
        // El enfermero también se entera de que el incidente ya no es suyo
        verify(notificacionService).crearNotificacion(eq(vencida.getEnfermero()), eq(pendiente),
                eq(TipoNotificacion.INCIDENTE_REASIGNADO), contains("volvió al despachador"));
    }

    @Test
    void conUnIncidenteAceptadoLaGuardiaSeExtiendeYLosPendientesVuelvenAlDespachador() {
        Guardia vencida = guardiaActiva(AHORA_UTC.minusMinutes(1));
        Incidente aceptado = incidenteActivo(30);
        Incidente pendiente = incidenteActivo(31);
        pendiente.setEstado(EstadoIncidente.PENDIENTE);
        pendiente.setAsignadoA(enfermero);
        when(guardiaRepository.findByEstadoAndFechaFinProgramadaLessThanEqual(GuardiaEstado.ACTIVA, AHORA_UTC))
                .thenReturn(List.of(vencida));
        when(incidenteRepository.findByAsignadoAIdAndEstadoIn(eq(9L), anyList())).thenReturn(List.of(aceptado, pendiente));

        assertEquals(0, service.cerrarGuardiasVencidas());

        assertEquals(GuardiaEstado.ACTIVA, vencida.getEstado());
        assertTrue(vencida.isTurnoExcedido());
        assertEquals(EstadoIncidente.EN_PROCESO, aceptado.getEstado());
        assertEquals(EstadoIncidente.PENDIENTE_REASIGNACION, pendiente.getEstado());
    }

    @Test
    void laGuardiaExtendidaSeCierraSolaCuandoTerminaElUltimoIncidente() {
        Guardia extendida = guardiaActiva(AHORA_UTC.minusHours(2));
        extendida.setTurnoExcedido(true);
        when(guardiaRepository.findByEstadoAndFechaFinProgramadaLessThanEqual(GuardiaEstado.ACTIVA, AHORA_UTC))
                .thenReturn(List.of(extendida));
        when(incidenteRepository.findByAsignadoAIdAndEstadoIn(anyLong(), anyList())).thenReturn(List.of());

        assertEquals(1, service.cerrarGuardiasVencidas());

        assertEquals(GuardiaEstado.FINALIZADA, extendida.getEstado());
        assertEquals(AHORA_UTC, extendida.getFechaFin());
    }

    @Test
    void unIncidenteActivoDeUnaGuardiaAnteriorNoImpideFinalizarLaActual() {
        Guardia guardia = guardiaActiva(AHORA_UTC.plusHours(5));
        Incidente viejo = incidenteActivo(1022);
        viejo.setFechaAsignacion(guardia.getFechaInicio().minusDays(40));
        when(guardiaRepository.findByIdAndEnfermeroUsername(50L, "enf1")).thenReturn(Optional.of(guardia));
        when(incidenteRepository.findByAsignadoAIdAndEstadoIn(eq(9L), anyList())).thenReturn(List.of(viejo));

        assertEquals(GuardiaEstado.FINALIZADA, service.finalizarGuardia(50L, enfermero).getEstado());
    }

    // ─── Guardia del Despachador (mismo criterio que la central de la Coordinación) ───

    private Usuario despachador() {
        Usuario des = new Usuario();
        des.setId(21L);
        des.setUsername("des1");
        des.setRol(Rol.DES);
        return des;
    }

    @Test
    void elDespachadorIniciaUnaGuardiaDeDespachoSinMovil() {
        GuardiaDTO dto = new GuardiaDTO();
        dto.setTurno("7-19");

        Guardia guardia = service.iniciarGuardia(despachador(), dto);

        assertEquals(TipoGuardia.DESPACHO, guardia.getTipoGuardia());
        assertEquals(null, guardia.getMovil());
        assertEquals(GuardiaEstado.ACTIVA, guardia.getEstado());
        assertEquals("7-19", guardia.getTurno());
    }

    @Test
    void laGuardiaDelDespachadorNoSeIniciaEnUnMovil() {
        assertThrows(IllegalArgumentException.class, () -> service.iniciarGuardia(despachador(), pedido("7-19")));
    }

    @Test
    void sinGuardiaDeDespachoActivaElDespachadorNoPuedeOperar() {
        Usuario des = despachador();
        when(guardiaRepository.findByEnfermeroUsernameAndEstadoAndTipoGuardia("des1", GuardiaEstado.ACTIVA, TipoGuardia.DESPACHO))
                .thenReturn(Optional.empty());

        assertThrows(ResourceConflictException.class, () -> service.exigirGuardiaDespachoActiva(des));
    }

    @Test
    void conGuardiaDeDespachoActivaElDespachadorPuedeOperar() {
        Usuario des = despachador();
        Guardia guardia = new Guardia();
        guardia.setTipoGuardia(TipoGuardia.DESPACHO);
        when(guardiaRepository.findByEnfermeroUsernameAndEstadoAndTipoGuardia("des1", GuardiaEstado.ACTIVA, TipoGuardia.DESPACHO))
                .thenReturn(Optional.of(guardia));

        assertEquals(guardia, service.exigirGuardiaDespachoActiva(des));
    }

    @Test
    void elCierreAutomaticoAvisaPorElCanalEnTiempoRealCuandoCambiaAlgo() {
        EventosTiempoRealService eventos = org.mockito.Mockito.mock(EventosTiempoRealService.class);
        GuardiaService conEventos = new GuardiaService(guardiaRepository, movilRepository, incidenteRepository,
                notificacionService, historialRepository, usuarioRepository, Clock.fixed(AHORA, ZoneOffset.UTC), eventos);
        when(guardiaRepository.findByEstadoAndFechaFinProgramadaLessThanEqual(GuardiaEstado.ACTIVA, AHORA_UTC))
                .thenReturn(List.of(guardiaActiva(AHORA_UTC.minusMinutes(1))));
        when(incidenteRepository.findByAsignadoAIdAndEstadoIn(eq(9L), anyList())).thenReturn(List.of());

        conEventos.cerrarGuardiasVencidas();

        verify(eventos).datosActualizados("guardias");
        verify(eventos).datosActualizados("incidentes");
    }

    @Test
    void sinGuardiasVencidasElCierreAutomaticoNoAvisaANadie() {
        EventosTiempoRealService eventos = org.mockito.Mockito.mock(EventosTiempoRealService.class);
        GuardiaService conEventos = new GuardiaService(guardiaRepository, movilRepository, incidenteRepository,
                notificacionService, historialRepository, usuarioRepository, Clock.fixed(AHORA, ZoneOffset.UTC), eventos);
        when(guardiaRepository.findByEstadoAndFechaFinProgramadaLessThanEqual(GuardiaEstado.ACTIVA, AHORA_UTC))
                .thenReturn(List.of());

        conEventos.cerrarGuardiasVencidas();

        org.mockito.Mockito.verifyNoInteractions(eventos);
    }
}
