package com.sigem.backend.service;

import com.sigem.backend.config.RelojConfig;
import com.sigem.backend.dto.GuardiaDTO;
import com.sigem.backend.exception.ResourceConflictException;
import com.sigem.backend.exception.ResourceNotFoundException;
import com.sigem.backend.model.EstadoIncidente;
import com.sigem.backend.model.EstadoMovil;
import com.sigem.backend.model.Guardia;
import com.sigem.backend.model.GuardiaEstado;
import com.sigem.backend.model.Incidente;
import com.sigem.backend.model.Movil;
import com.sigem.backend.model.Rol;
import com.sigem.backend.model.TipoGuardia;
import com.sigem.backend.model.TipoNotificacion;
import com.sigem.backend.model.TurnoGuardia;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.GuardiaRepository;
import com.sigem.backend.model.IncidenteHistorialAsignacion;
import com.sigem.backend.model.TipoDesasignacion;
import com.sigem.backend.repository.IncidenteHistorialAsignacionRepository;
import com.sigem.backend.repository.IncidenteRepository;
import com.sigem.backend.repository.UsuarioRepository;
import com.sigem.backend.repository.MovilRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class GuardiaService {

    private static final Logger log = LoggerFactory.getLogger(GuardiaService.class);
    private static final List<EstadoIncidente> INCIDENTES_ACTIVOS =
            List.of(EstadoIncidente.PENDIENTE, EstadoIncidente.EN_PROCESO);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    private final GuardiaRepository guardiaRepository;
    private final MovilRepository movilRepository;
    private final IncidenteRepository incidenteRepository;
    private final NotificacionService notificacionService;
    private final IncidenteHistorialAsignacionRepository historialRepository;
    private final UsuarioRepository usuarioRepository;
    private final Clock clock;
    /** Canal de tiempo real; null en los tests que no lo usan. */
    private final EventosTiempoRealService eventos;

    public GuardiaService(GuardiaRepository guardiaRepository, MovilRepository movilRepository,
                          IncidenteRepository incidenteRepository, NotificacionService notificacionService,
                          IncidenteHistorialAsignacionRepository historialRepository, UsuarioRepository usuarioRepository,
                          Clock clock) {
        this(guardiaRepository, movilRepository, incidenteRepository, notificacionService, historialRepository,
                usuarioRepository, clock, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public GuardiaService(GuardiaRepository guardiaRepository, MovilRepository movilRepository,
                          IncidenteRepository incidenteRepository, NotificacionService notificacionService,
                          IncidenteHistorialAsignacionRepository historialRepository, UsuarioRepository usuarioRepository,
                          Clock clock, EventosTiempoRealService eventos) {
        this.eventos = eventos;
        this.guardiaRepository = guardiaRepository;
        this.movilRepository = movilRepository;
        this.incidenteRepository = incidenteRepository;
        this.notificacionService = notificacionService;
        this.historialRepository = historialRepository;
        this.usuarioRepository = usuarioRepository;
        this.clock = clock;
    }

    public List<Guardia> listarDeUsuario(Usuario usuario) {
        return guardiaRepository.findByEnfermeroUsernameOrderByFechaInicioDesc(usuario.getUsername());
    }

    /**
     * Mientras el Despachador no inicie su guardia de despacho no puede registrar ni gestionar
     * incidentes (mismo criterio que la Coordinación con la central). Devuelve la guardia activa.
     */
    public Guardia exigirGuardiaDespachoActiva(Usuario despachador) {
        return guardiaRepository.findByEnfermeroUsernameAndEstadoAndTipoGuardia(
                        despachador.getUsername(), GuardiaEstado.ACTIVA, TipoGuardia.DESPACHO)
                .orElseThrow(() -> new ResourceConflictException(
                        "Iniciá tu guardia de despacho para registrar o gestionar incidentes"));
    }

    public void exigirGuardiaCentralActiva(Usuario coordinador) {
        if (coordinador.getRol() != Rol.JEF) return;
        guardiaRepository.findByEnfermeroUsernameAndEstadoAndTipoGuardia(
                        coordinador.getUsername(), GuardiaEstado.ACTIVA, TipoGuardia.CENTRAL)
                .orElseThrow(() -> new ResourceConflictException(
                        "Iniciá tu guardia en la central de operaciones para acceder a esta sección"));
    }

    /** Catálogo de turnos con lo que se puede iniciar ahora, según el reloj del servidor. */
    public Map<String, Object> turnosDisponibles() {
        ZonedDateTime ahora = ahoraNegocio();
        List<Map<String, Object>> turnos = new ArrayList<>();
        for (TurnoGuardia turno : TurnoGuardia.values()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("codigo", turno.getCodigo());
            item.put("etiqueta", turno.getEtiqueta());
            turno.ventanaVigente(ahora).ifPresentOrElse(v -> {
                item.put("disponible", true);
                item.put("inicio", v.inicio().toOffsetDateTime().toString());
                item.put("fin", v.fin().toOffsetDateTime().toString());
            }, () -> {
                item.put("disponible", false);
                item.put("disponibleDesde", turno.proximoInicioPermitido(ahora).toOffsetDateTime().toString());
            });
            turnos.add(item);
        }
        Map<String, Object> respuesta = new LinkedHashMap<>();
        respuesta.put("ahora", clock.instant().toString());
        respuesta.put("zona", RelojConfig.ZONA_NEGOCIO.getId());
        respuesta.put("toleranciaMinutos", TurnoGuardia.TOLERANCIA_INICIO.toMinutes());
        respuesta.put("turnos", turnos);
        return respuesta;
    }

    @Transactional
    public Guardia iniciarGuardia(Usuario enfermero, GuardiaDTO dto) {
        if (dto.getTurno() == null || dto.getTurno().isBlank()) {
            throw new IllegalArgumentException("Debe seleccionarse un turno");
        }
        TurnoGuardia turno = TurnoGuardia.desdeCodigo(dto.getTurno())
                .orElseThrow(() -> new IllegalArgumentException("El turno seleccionado no es válido"));
        if (guardiaRepository.existsByEnfermeroUsernameAndEstado(enfermero.getUsername(), GuardiaEstado.ACTIVA)) {
            throw new ResourceConflictException(
                    "Ya tenés una guardia activa. Finalizala antes de iniciar otra.");
        }

        ZonedDateTime ahora = ahoraNegocio();
        TurnoGuardia.Ventana ventana = turno.ventanaVigente(ahora)
                .orElseThrow(() -> new ResourceConflictException(
                        "El " + turno.getEtiqueta().toLowerCase() + " todavía no puede iniciarse. "
                                + "Podés iniciarlo desde las "
                                + turno.proximoInicioPermitido(ahora).format(HORA) + " (hora de Argentina)."));

        boolean coordinador = enfermero.getRol() == Rol.JEF;
        boolean despachador = enfermero.getRol() == Rol.DES;
        Movil movil = null;
        if (coordinador || despachador) {
            if (dto.getMovilId() != null) {
                throw new IllegalArgumentException(coordinador
                        ? "La guardia del coordinador se inicia en la central, sin asignar un móvil"
                        : "La guardia del despachador se inicia en la central, sin asignar un móvil");
            }
        } else {
            if (dto.getMovilId() == null) {
                throw new IllegalArgumentException("Debe seleccionarse un móvil operativo");
            }
            // Lock del móvil: evita iniciar la guardia mientras se lo está dando de baja
            movil = movilRepository.findByIdForUpdate(dto.getMovilId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Móvil no encontrado con id: " + dto.getMovilId()));
            if (movil.getEstadoMovil() != EstadoMovil.OPERATIVO) {
                throw new ResourceConflictException("El móvil seleccionado no está operativo");
            }
            if (guardiaRepository.existsByMovilIdAndEstado(movil.getId(), GuardiaEstado.ACTIVA)) {
                throw new ResourceConflictException(
                        "El móvil seleccionado ya tiene una guardia activa de otro enfermero");
            }
        }

        Guardia guardia = new Guardia();
        guardia.setEnfermero(enfermero);
        guardia.setMovil(movil);
        guardia.setTipoGuardia(coordinador ? TipoGuardia.CENTRAL : despachador ? TipoGuardia.DESPACHO : TipoGuardia.MOVIL);
        guardia.setTurno(turno.getCodigo());
        guardia.setFechaInicio(ahoraUtc());
        guardia.setFechaFinProgramada(aUtc(ventana.fin()));
        guardia.setEstado(GuardiaEstado.ACTIVA);

        return guardiaRepository.save(guardia);
    }

    @Transactional
    public Guardia finalizarGuardia(Long id, Usuario enfermero) {
        Guardia guardia = guardiaRepository.findByIdAndEnfermeroUsername(id, enfermero.getUsername())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Guardia no encontrada o no perteneciente al usuario"));
        if (guardia.getEstado() == GuardiaEstado.FINALIZADA) {
            throw new ResourceConflictException("La guardia ya fue finalizada");
        }
        List<Incidente> activos = incidentesActivos(guardia);
        if (!activos.isEmpty()) {
            throw new ResourceConflictException("No podés finalizar la guardia: tenés "
                    + activos.size() + (activos.size() == 1 ? " incidente activo (" : " incidentes activos (")
                    + numeros(activos) + "). Finalizalos o pedí su reasignación.");
        }
        guardia.setEstado(GuardiaEstado.FINALIZADA);
        guardia.setFechaFin(ahoraUtc());
        return guardiaRepository.save(guardia);
    }

    /**
     * Cierra las guardias cuyo turno terminó. Solo un incidente ya aceptado (EN_PROCESO) extiende la guardia
     * (turno excedido) hasta que se finalice. Los que siguen pendientes de aceptar vuelven al despachador
     * para reasignarlos, con una notificación de que terminó el turno del enfermero.
     *
     * @return cantidad de guardias cerradas en esta pasada
     */
    @Transactional
    public int cerrarGuardiasVencidas() {
        LocalDateTime ahora = ahoraUtc();
        int cerradas = 0;
        boolean huboCambios = false;
        for (Guardia guardia : guardiaRepository.findByEstadoAndFechaFinProgramadaLessThanEqual(
                GuardiaEstado.ACTIVA, ahora)) {
            Usuario enfermero = guardia.getEnfermero();
            List<Incidente> activos = incidentesActivos(guardia);
            List<Incidente> sinAceptar = activos.stream()
                    .filter(i -> i.getEstado() == EstadoIncidente.PENDIENTE)
                    .toList();
            sinAceptar.forEach(i -> devolverAlDespachador(i, guardia));
            huboCambios |= !sinAceptar.isEmpty();
            activos = activos.stream().filter(i -> i.getEstado() == EstadoIncidente.EN_PROCESO).toList();
            if (!activos.isEmpty()) {
                if (!guardia.isTurnoExcedido()) {
                    huboCambios = true;
                    guardia.setTurnoExcedido(true);
                    guardiaRepository.save(guardia);
                    notificacionService.crearNotificacion(enfermero, null, TipoNotificacion.GUARDIA_TURNO_EXCEDIDO,
                            "Tu turno " + guardia.getTurno() + " terminó, pero tenés incidentes activos ("
                                    + numeros(activos) + "). La guardia sigue abierta hasta que los finalices.");
                }
                continue;
            }
            boolean excedida = guardia.isTurnoExcedido();
            guardia.setEstado(GuardiaEstado.FINALIZADA);
            guardia.setFechaFin(excedida ? ahora : guardia.getFechaFinProgramada());
            guardia.setCierreAutomatico(true);
            guardiaRepository.save(guardia);
            notificacionService.crearNotificacion(enfermero, null, TipoNotificacion.GUARDIA_CERRADA_AUTOMATICAMENTE,
                    excedida
                            ? "Tu guardia (turno " + guardia.getTurno() + ") se cerró automáticamente al finalizar "
                              + "tu último incidente activo. El turno ya había terminado."
                            : "Tu guardia (turno " + guardia.getTurno() + ") se cerró automáticamente porque "
                              + "terminó el turno a las " + aNegocio(guardia.getFechaFinProgramada()).format(FECHA_HORA) + ".");
            cerradas++;
        }
        if (cerradas > 0) {
            log.info("Cierre automático de guardias: {} guardia(s) finalizada(s)", cerradas);
        }
        // Lo hace el scheduler, no un pedido HTTP: se avisa a mano para que las pantallas se actualicen
        if ((huboCambios || cerradas > 0) && eventos != null) {
            eventos.datosActualizados("guardias");
            eventos.datosActualizados("incidentes");
        }
        return cerradas;
    }

    /** El turno terminó sin que el enfermero aceptara el incidente: se desasigna y queda para reasignar. */
    private void devolverAlDespachador(Incidente incidente, Guardia guardia) {
        Usuario enfermero = incidente.getAsignadoA();
        IncidenteHistorialAsignacion historial = new IncidenteHistorialAsignacion();
        historial.setIncidente(incidente);
        historial.setEnfermero(enfermero);
        historial.setMovil(incidente.getMovil());
        historial.setTipo(TipoDesasignacion.FIN_DE_TURNO);
        historial.setMotivo("Terminó el turno " + guardia.getTurno() + " sin que se aceptara el incidente");
        historialRepository.save(historial);

        incidente.setAsignadoA(null);
        incidente.setMovil(null);
        incidente.setEstado(EstadoIncidente.PENDIENTE_REASIGNACION);
        incidenteRepository.save(incidente);

        String nombre = enfermero == null ? "el enfermero asignado"
                : (enfermero.getNombre() + " " + enfermero.getApellido()).trim();
        String mensaje = "Incidente #" + (incidente.getNumeroIncidente() != null ? incidente.getNumeroIncidente() : incidente.getId())
                + ": terminó el turno de " + nombre + " sin que lo aceptara. Reasignalo a otra guardia.";
        // Avisa a los despachadores de guardia; si no hay ninguno, a todos los activos
        // (el que lo creó puede no estar de turno)
        List<Usuario> despachadores = guardiaRepository
                .findByEstadoAndTipoGuardiaOrderByFechaInicioDesc(GuardiaEstado.ACTIVA, TipoGuardia.DESPACHO).stream()
                .map(Guardia::getEnfermero)
                .filter(u -> u != null && u.isActivo())
                .distinct()
                .toList();
        if (despachadores.isEmpty()) {
            despachadores = usuarioRepository.findByRolOrderByApellidoAscNombreAsc(Rol.DES).stream()
                    .filter(u -> u.isActivo())
                    .toList();
        }
        if (despachadores.isEmpty() && incidente.getCreadoPor() != null) {
            despachadores = List.of(incidente.getCreadoPor());
        }
        despachadores.forEach(d -> notificacionService.crearNotificacion(
                d, incidente, TipoNotificacion.INCIDENTE_DEVUELTO_FIN_TURNO, mensaje));
        // Al enfermero también: si lo tenía abierto en pantalla, sabe por qué ya no lo ve
        if (enfermero != null) {
            notificacionService.crearNotificacion(enfermero, incidente, TipoNotificacion.INCIDENTE_REASIGNADO,
                    "Terminó tu turno sin que aceptaras el incidente #"
                            + (incidente.getNumeroIncidente() != null ? incidente.getNumeroIncidente() : incidente.getId())
                            + ": volvió al despachador para reasignarlo.");
        }
    }

    /**
     * Incidentes PENDIENTE/EN_PROCESO asignados al enfermero durante esta guardia. Los que quedaron
     * activos de guardias anteriores no cuentan: los resuelve el despachador (cancelar o reasignar).
     */
    public List<Incidente> incidentesActivos(Guardia guardia) {
        Usuario enfermero = guardia.getEnfermero();
        if (enfermero == null || enfermero.getId() == null) return List.of();
        return incidenteRepository.findByAsignadoAIdAndEstadoIn(enfermero.getId(), INCIDENTES_ACTIVOS).stream()
                .filter(i -> asignadoDuranteLaGuardia(i, guardia))
                .toList();
    }

    /** El incidente se asignó después de que empezó la guardia (sin fechas, se considera que sí). */
    public static boolean asignadoDuranteLaGuardia(Incidente incidente, Guardia guardia) {
        return incidente.getFechaAsignacion() == null || guardia.getFechaInicio() == null
                || !incidente.getFechaAsignacion().isBefore(guardia.getFechaInicio());
    }

    private static String numeros(List<Incidente> incidentes) {
        return incidentes.stream()
                .map(i -> "#" + (i.getNumeroIncidente() != null ? i.getNumeroIncidente() : i.getId()))
                .collect(Collectors.joining(", "));
    }

    private ZonedDateTime ahoraNegocio() {
        return ZonedDateTime.now(clock).withZoneSameInstant(RelojConfig.ZONA_NEGOCIO);
    }

    private LocalDateTime ahoraUtc() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    private static LocalDateTime aUtc(ZonedDateTime fecha) {
        return fecha.withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private static ZonedDateTime aNegocio(LocalDateTime utc) {
        return utc.atZone(ZoneOffset.UTC).withZoneSameInstant(RelojConfig.ZONA_NEGOCIO);
    }
}
