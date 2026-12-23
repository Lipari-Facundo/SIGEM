package com.sigem.backend.service;

import com.sigem.backend.repository.ControlMovilRepository;

import com.sigem.backend.dto.IncidenteEdicionDTO;
import com.sigem.backend.exception.ResourceConflictException;
import com.sigem.backend.exception.ResourceNotFoundException;
import com.sigem.backend.dto.IncidenteCreateDTO;
import com.sigem.backend.model.*;
import com.sigem.backend.repository.GuardiaRepository;
import com.sigem.backend.repository.IncidenteRepository;
import com.sigem.backend.repository.IncidenteHistorialAsignacionRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class IncidenteService {

    private static final List<EstadoIncidente> ESTADOS_QUE_OCUPAN =
            List.of(EstadoIncidente.PENDIENTE, EstadoIncidente.EN_PROCESO);

    private final IncidenteRepository incidenteRepository;
    private final GuardiaRepository guardiaRepository;
    private final NotificacionService notificacionService;
    private final IncidenteHistorialAsignacionRepository historialRepository;
    private final ControlMovilRepository controlMovilRepository;

    public IncidenteService(IncidenteRepository incidenteRepository,
                            GuardiaRepository guardiaRepository,
                            NotificacionService notificacionService,
                            IncidenteHistorialAsignacionRepository historialRepository,
                            ControlMovilRepository controlMovilRepository) {
        this.incidenteRepository = incidenteRepository;
        this.guardiaRepository = guardiaRepository;
        this.notificacionService = notificacionService;
        this.historialRepository = historialRepository;
        this.controlMovilRepository = controlMovilRepository;
    }

    /**
     * Incidentes del enfermero: los activos solo si se asignaron durante su guardia actual
     * (al iniciar una guardia no arrastra activos de guardias anteriores) y todo su historial cerrado.
     */
    public List<Incidente> listarAsignados(Usuario usuario) {
        Guardia guardiaActiva = guardiaRepository
                .findByEnfermeroUsernameAndEstado(usuario.getUsername(), GuardiaEstado.ACTIVA)
                .orElse(null);
        return incidenteRepository
                .findByAsignadoAUsernameOrderByFechaAsignacionDesc(usuario.getUsername()).stream()
                .filter(i -> !ESTADOS_QUE_OCUPAN.contains(i.getEstado())
                        || (guardiaActiva != null && GuardiaService.asignadoDuranteLaGuardia(i, guardiaActiva)))
                .toList();
    }

    @Transactional
    public Incidente crearIncidente(IncidenteCreateDTO dto, Usuario creador) {
        // Sin guardia de despacho iniciada no se registran incidentes (también lo frena el controlador).
        Guardia guardiaDespacho = guardiaRepository.findByEnfermeroUsernameAndEstadoAndTipoGuardia(
                        creador.getUsername(), GuardiaEstado.ACTIVA, TipoGuardia.DESPACHO)
                .orElseThrow(() -> new ResourceConflictException(
                        "Iniciá tu guardia de despacho para registrar o gestionar incidentes"));
        validarCreacion(dto);

        Guardia guardia = guardiaRepository
                .findByIdAndEstadoAndTipoGuardia(dto.getGuardiaId(), GuardiaEstado.ACTIVA, TipoGuardia.MOVIL)
                .orElseThrow(() -> new ResourceNotFoundException(
                    "Guardia móvil activa no encontrada para el id proporcionado"));
        validarTurnoVigente(guardia);
        validarEnfermeroDisponible(guardia);

        Incidente incidente = new Incidente();
        incidente.setTitulo(dto.getTitulo() != null && !dto.getTitulo().isBlank()
                ? dto.getTitulo() : "Sin título");
        incidente.setDescripcion(dto.getDescripcion());
        incidente.setUbicacion(dto.getUbicacion());
        incidente.setMotivo(dto.getMotivo());
        incidente.setPacienteNombre(dto.getPacienteNombre() != null
                ? dto.getPacienteNombre() : "");
        incidente.setPacienteDni(dto.getPacienteDni() != null
                ? dto.getPacienteDni() : "");
        incidente.setPrioridad(dto.getPrioridad());

        Long max = incidenteRepository.findMaxNumeroIncidente();
        incidente.setNumeroIncidente(max == null ? 1L : max + 1);

        incidente.setAsignadoA(guardia.getEnfermero());
        incidente.setCreadoPor(creador);
        incidente.setGuardiaDespacho(guardiaDespacho);
        incidente.setMovil(guardia.getMovil());
        incidente.setFechaAsignacion(LocalDateTime.now());
        incidente.setEstado(EstadoIncidente.PENDIENTE);

        Incidente incidenteGuardado = incidenteRepository.save(incidente);
        notificacionService.crearNotificacionAsignacion(
            guardia.getEnfermero(), incidenteGuardado);

        return incidenteGuardado;
    }

    // Seguimiento del despachador: todos los incidentes, sin importar quién los creó (más recientes primero)
    public List<Incidente> listarSeguimiento() {
        return incidenteRepository.listarParaSeguimiento();
    }

    // Editar los datos de un incidente abierto (la asignación se cambia con reasignar)
    @Transactional
    public Incidente editar(Long id, IncidenteEdicionDTO dto) {
        Incidente incidente = incidenteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró el incidente " + id));
        if (incidente.getEstado() == EstadoIncidente.FINALIZADO || incidente.getEstado() == EstadoIncidente.CANCELADO) {
            throw new ResourceConflictException("Un incidente finalizado o cancelado no se puede editar");
        }
        List<String> cambios = cambiosDeEdicion(incidente, dto);
        if (dto.getTitulo() != null && !dto.getTitulo().isBlank()) {
            incidente.setTitulo(dto.getTitulo().trim());
        }
        incidente.setDescripcion(dto.getDescripcion());
        incidente.setUbicacion(dto.getUbicacion().trim());
        incidente.setMotivo(dto.getMotivo().trim());
        incidente.setPacienteNombre(dto.getPacienteNombre() != null ? dto.getPacienteNombre().trim() : "");
        incidente.setPacienteDni(dto.getPacienteDni() != null ? dto.getPacienteDni().trim() : "");
        incidente.setPrioridad(dto.getPrioridad());
        Incidente guardado = incidenteRepository.save(incidente);
        // El enfermero asignado tiene que enterarse: puede estar yendo a la ubicación anterior
        if (!cambios.isEmpty() && guardado.getAsignadoA() != null
                && (guardado.getEstado() == EstadoIncidente.PENDIENTE || guardado.getEstado() == EstadoIncidente.EN_PROCESO)) {
            notificacionService.crearNotificacionReemplazando(guardado.getAsignadoA(), guardado,
                    TipoNotificacion.INCIDENTE_MODIFICADO,
                    "El despachador modificó el incidente " + numero(guardado) + " (cambió " + String.join(", ", cambios)
                            + "). Datos actuales: " + datosActuales(guardado) + ".");
        }
        return guardado;
    }

    /** Qué datos cambian con la edición, en palabras para el aviso al enfermero. */
    private static List<String> cambiosDeEdicion(Incidente actual, IncidenteEdicionDTO dto) {
        List<String> cambios = new ArrayList<>();
        if (dto.getPrioridad() != null && dto.getPrioridad() != actual.getPrioridad()) cambios.add("la prioridad");
        if (distinto(actual.getUbicacion(), dto.getUbicacion())) cambios.add("la ubicación");
        if (distinto(actual.getMotivo(), dto.getMotivo())) cambios.add("el motivo");
        if (distinto(actual.getDescripcion(), dto.getDescripcion())) cambios.add("la descripción");
        if (distinto(actual.getPacienteNombre(), dto.getPacienteNombre()) || distinto(actual.getPacienteDni(), dto.getPacienteDni())) {
            cambios.add("los datos del paciente");
        }
        if (dto.getTitulo() != null && !dto.getTitulo().isBlank() && distinto(actual.getTitulo(), dto.getTitulo())) {
            cambios.add("el título");
        }
        return cambios;
    }

    /** Prioridad, ubicación y motivo vigentes, para que el aviso muestre los datos y no solo qué cambió. */
    private static String datosActuales(Incidente incidente) {
        List<String> datos = new ArrayList<>();
        if (incidente.getPrioridad() != null) {
            datos.add("Prioridad " + incidente.getPrioridad().name().toLowerCase(java.util.Locale.ROOT));
        }
        if (incidente.getUbicacion() != null && !incidente.getUbicacion().isBlank()) {
            datos.add("Ubicación: " + incidente.getUbicacion().trim());
        }
        if (incidente.getMotivo() != null && !incidente.getMotivo().isBlank()) {
            datos.add("Motivo: " + incidente.getMotivo().trim());
        }
        return String.join(" · ", datos);
    }

    private static boolean distinto(String actual, String nuevo) {
        String a = actual == null ? "" : actual.trim();
        String b = nuevo == null ? "" : nuevo.trim();
        return !a.equals(b);
    }

    private static String numero(Incidente incidente) {
        return "#" + (incidente.getNumeroIncidente() != null ? incidente.getNumeroIncidente() : incidente.getId());
    }

    private static String nombreDe(Usuario usuario) {
        if (usuario == null) return "El enfermero";
        String nombre = ((usuario.getNombre() == null ? "" : usuario.getNombre()) + " "
                + (usuario.getApellido() == null ? "" : usuario.getApellido())).trim();
        return nombre.isEmpty() ? usuario.getUsername() : nombre;
    }

    /** Aviso al despachador que registró el incidente cuando el enfermero avanza con la atención. */
    private void avisarAlDespachador(Incidente incidente, TipoNotificacion tipo, String mensaje) {
        if (incidente.getCreadoPor() != null) {
            notificacionService.crearNotificacionReemplazando(incidente.getCreadoPor(), incidente, tipo, mensaje);
        }
    }

    public List<Incidente> listarPorUsuarioRelacionado(Long userId) {
        return incidenteRepository.findByCreadoPorIdOrAsignadoAId(userId);
    }

    public List<Guardia> listarGuardiasActivas() {
            return guardiaRepository.findByEstadoAndTipoGuardiaOrderByFechaInicioDesc(
                            GuardiaEstado.ACTIVA, TipoGuardia.MOVIL)
            .stream()
            .filter(guardia -> turnoVigente(guardia) && estaDisponible(guardia))
            .toList();
    }

        @Transactional
        public Incidente rechazarIncidente(Long incidenteId, Usuario enfermero, String motivo) {
        Incidente incidente = incidenteRepository.findById(incidenteId)
            .orElseThrow(() -> new RuntimeException("No se encontró el incidente " + incidenteId));

        if (incidente.getEstado() != EstadoIncidente.PENDIENTE) {
            throw new RuntimeException("No se puede rechazar el incidente porque está en estado "
                + incidente.getEstado());
        }
        if (incidente.getAsignadoA() == null
            || !incidente.getAsignadoA().getId().equals(enfermero.getId())) {
            throw new RuntimeException("No se puede rechazar el incidente porque no está asignado al enfermero autenticado");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new RuntimeException("El motivo de rechazo es obligatorio");
        }

        Usuario enfermeroAnterior = incidente.getAsignadoA();
        Movil movilAnterior = incidente.getMovil();
        guardarHistorial(incidente, enfermeroAnterior, movilAnterior,
            TipoDesasignacion.RECHAZO, motivo.trim());

        incidente.setAsignadoA(null);
        incidente.setMovil(null);
        incidente.setEstado(EstadoIncidente.PENDIENTE_REASIGNACION);

        if (incidente.getCreadoPor() != null) {
            notificacionService.crearNotificacion(
                incidente.getCreadoPor(), incidente, TipoNotificacion.INCIDENTE_RECHAZADO,
                "Un enfermero rechazó el incidente: " + motivo.trim());
        }
        return incidenteRepository.save(incidente);
        }

        @Transactional
        public Incidente marcarLlegada(Long incidenteId, Usuario enfermero) {
        Incidente incidente = incidenteRepository.findById(incidenteId)
            .orElseThrow(() -> new RuntimeException("No se encontró el incidente " + incidenteId));

        if (incidente.getEstado() != EstadoIncidente.EN_PROCESO) {
            throw new RuntimeException("No se puede registrar la llegada porque el incidente no está en proceso");
        }
        if (incidente.getAsignadoA() == null
            || !incidente.getAsignadoA().getId().equals(enfermero.getId())) {
            throw new RuntimeException("No se puede registrar la llegada porque el incidente no está asignado al enfermero autenticado");
        }
        if (incidente.getFechaLlegadaLugar() != null) {
            throw new RuntimeException("Ya se registró la llegada a este incidente");
        }

        incidente.setFechaLlegadaLugar(LocalDateTime.now());
        Incidente guardado = incidenteRepository.save(incidente);
        avisarAlDespachador(guardado, TipoNotificacion.INCIDENTE_LLEGADA,
                nombreDe(enfermero) + " llegó al lugar del incidente " + numero(guardado) + ".");
        return guardado;
        }

        @Transactional
        public Incidente reasignarIncidente(Long incidenteId, Long nuevaGuardiaId, Usuario despachador) {
        Incidente incidente = incidenteRepository.findById(incidenteId)
            .orElseThrow(() -> new RuntimeException("No se encontró el incidente " + incidenteId));

        EstadoIncidente estadoAnterior = incidente.getEstado();
        if (estadoAnterior == EstadoIncidente.EN_PROCESO
            && incidente.getFechaLlegadaLugar() != null) {
            throw new RuntimeException(
                "No se puede reasignar: el enfermero ya llegó al lugar y está atendiendo al paciente.");
        }
        if (estadoAnterior != EstadoIncidente.PENDIENTE
            && estadoAnterior != EstadoIncidente.PENDIENTE_REASIGNACION
            && estadoAnterior != EstadoIncidente.EN_PROCESO) {
            throw new RuntimeException("No se puede reasignar un incidente en estado "
                + incidente.getEstado());
        }
        if (nuevaGuardiaId == null) {
            throw new RuntimeException("Debe seleccionar una guardia activa para reasignar el incidente");
        }

        Guardia nuevaGuardia = guardiaRepository.findByIdAndEstadoAndTipoGuardia(
                        nuevaGuardiaId, GuardiaEstado.ACTIVA, TipoGuardia.MOVIL)
            .orElseThrow(() -> new RuntimeException("La guardia móvil seleccionada no existe o no está activa"));

        Usuario enfermeroAnterior = incidente.getAsignadoA();
        if (enfermeroAnterior == null
                || !enfermeroAnterior.getId().equals(nuevaGuardia.getEnfermero().getId())) {
            validarTurnoVigente(nuevaGuardia);
            validarEnfermeroDisponible(nuevaGuardia);
        }
        if (enfermeroAnterior != null) {
            guardarHistorial(incidente, enfermeroAnterior, incidente.getMovil(),
                TipoDesasignacion.REASIGNACION_DESPACHADOR, null);
            String mensaje = estadoAnterior == EstadoIncidente.EN_PROCESO
                ? "Se te reasignó un incidente que tenías en camino. El servicio fue derivado a otro móvil."
                : "Tu incidente fue reasignado a otro móvil: " + nuevaGuardia.getMovil().etiqueta();
            notificacionService.crearNotificacion(
                enfermeroAnterior, incidente, TipoNotificacion.INCIDENTE_REASIGNADO, mensaje);
        }

        incidente.setAsignadoA(nuevaGuardia.getEnfermero());
        incidente.setMovil(nuevaGuardia.getMovil());
        incidente.setEstado(EstadoIncidente.PENDIENTE);
        liberarExcepcionDe(incidente);
        incidente.setFechaLlegadaLugar(null);
        incidente.setFechaAsignacion(LocalDateTime.now());

        Incidente guardado = incidenteRepository.save(incidente);
        notificacionService.crearNotificacionAsignacion(nuevaGuardia.getEnfermero(), guardado);
        return guardado;
        }

        @Transactional
        public Incidente cancelarIncidente(Long incidenteId, String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new RuntimeException("El motivo de cancelación es obligatorio");
        }

        Incidente incidente = incidenteRepository.findById(incidenteId)
            .orElseThrow(() -> new RuntimeException("No se encontró el incidente " + incidenteId));

        if (incidente.getEstado() != EstadoIncidente.PENDIENTE
            && incidente.getEstado() != EstadoIncidente.PENDIENTE_REASIGNACION
            && incidente.getEstado() != EstadoIncidente.EN_PROCESO) {
            throw new RuntimeException("No se puede cancelar un incidente en estado "
                + incidente.getEstado());
        }

        String motivoLimpio = motivo.trim();
        Usuario enfermero = incidente.getAsignadoA();
        Movil movil = incidente.getMovil();
        if (enfermero != null) {
            guardarHistorial(incidente, enfermero, movil, TipoDesasignacion.CANCELACION, motivoLimpio);
        }

        liberarExcepcionDe(incidente);
        incidente.setMotivoCancelacion(motivoLimpio);
        incidente.setEstado(EstadoIncidente.CANCELADO);
        incidente.setFechaCierre(LocalDateTime.now());
        incidente.setAsignadoA(null);
        incidente.setMovil(null);

        Incidente cancelado = incidenteRepository.save(incidente);
        if (enfermero != null) {
            notificacionService.crearNotificacionReemplazando(
                enfermero, cancelado, TipoNotificacion.INCIDENTE_CANCELADO,
                "El incidente " + numero(cancelado) + " (" + datosActuales(cancelado) + ") fue cancelado. Motivo: "
                        + motivoLimpio);
        }
        return cancelado;
        }

        @Transactional(readOnly = true)
        public List<Incidente> listarPendientesReasignacion() {
        List<Incidente> pendientes = incidenteRepository
            .findByEstadoOrderByFechaAsignacionAsc(EstadoIncidente.PENDIENTE_REASIGNACION);
        pendientes.forEach(incidente -> historialRepository
            .findByIncidenteIdOrderByFechaDesc(incidente.getId())
            .stream()
            .filter(historial -> historial.getTipo() == TipoDesasignacion.RECHAZO
                || historial.getTipo() == TipoDesasignacion.FIN_DE_TURNO)
            .findFirst()
            .ifPresent(historial -> {
                incidente.setMotivoUltimoRechazo(historial.getMotivo());
                incidente.setTipoUltimaDevolucion(historial.getTipo().name());
            }));
        return pendientes;
        }

        private void guardarHistorial(Incidente incidente, Usuario enfermero, Movil movil,
                      TipoDesasignacion tipo, String motivo) {
        IncidenteHistorialAsignacion historial = new IncidenteHistorialAsignacion();
        historial.setIncidente(incidente);
        historial.setEnfermero(enfermero);
        historial.setMovil(movil);
        historial.setTipo(tipo);
        historial.setMotivo(motivo);
        historialRepository.save(historial);
        }

    private void validarEnfermeroDisponible(Guardia guardia) {
        Usuario enfermero = guardia.getEnfermero();
        activosDeLaGuardia(guardia).stream().findFirst().ifPresent(incidente -> {
            String nombre = enfermero.getNombre() + " " + enfermero.getApellido();
            throw new ResourceConflictException("No se puede asignar: " + nombre
                    + " ya tiene el incidente #" + incidente.getNumeroIncidente()
                    + " activo y no puede atender dos casos a la vez.");
        });
    }

    private void validarTurnoVigente(Guardia guardia) {
        if (!turnoVigente(guardia)) {
            throw new ResourceConflictException(
                    "El turno de esa guardia ya terminó: no se le pueden asignar incidentes nuevos.");
        }
    }

    /** La guardia no venció: no excedió el turno y su fin programado todavía no llegó. */
    private boolean turnoVigente(Guardia guardia) {
        return !guardia.isTurnoExcedido()
                && (guardia.getFechaFinProgramada() == null
                    || guardia.getFechaFinProgramada().isAfter(LocalDateTime.now()));
    }

    private boolean estaDisponible(Guardia guardia) {
        return activosDeLaGuardia(guardia).isEmpty();
    }

    private List<Incidente> activosDeLaGuardia(Guardia guardia) {
        Usuario enfermero = guardia.getEnfermero();
        if (enfermero == null || enfermero.getId() == null) return List.of();
        return incidenteRepository.findByAsignadoAIdAndEstadoIn(enfermero.getId(), ESTADOS_QUE_OCUPAN).stream()
                .filter(i -> GuardiaService.asignadoDuranteLaGuardia(i, guardia))
                .toList();
    }

    public List<Incidente> listarTodos() {
        return incidenteRepository.findAll(
                Sort.by(Sort.Direction.DESC, "fechaAsignacion"));
    }

    // ─── Actualizar estado con lógica de RECHAZADO ────────────

    @Transactional
    public Incidente actualizarEstado(Long id, Usuario usuario, String estado) {
        Incidente incidente = incidenteRepository
                .findByIdAndAsignadoAUsername(id, usuario.getUsername())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Incidente no encontrado o no asignado al enfermero"));

        EstadoIncidente nuevoEstado;
        try {
            nuevoEstado = EstadoIncidente.valueOf(estado);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalArgumentException("Estado de incidente inválido: " + estado);
        }

        if (nuevoEstado == EstadoIncidente.RECHAZADO) {
            throw new IllegalArgumentException(
                    "El rechazo debe realizarse desde el endpoint de rechazo con un motivo obligatorio");
        }
        validarTransicion(incidente.getEstado(), nuevoEstado);
        if (nuevoEstado == EstadoIncidente.FINALIZADO && incidente.getFechaLlegadaLugar() == null) {
            throw new ResourceConflictException("Marcá la llegada al lugar antes de finalizar el incidente");
        }

        Guardia guardia = guardiaRepository.findByEnfermeroUsernameAndEstado(usuario.getUsername(), GuardiaEstado.ACTIVA)
                .filter(g -> g.getTipoGuardia() == TipoGuardia.MOVIL)
                .orElse(null);
        if (nuevoEstado == EstadoIncidente.EN_PROCESO) {
            exigirControlOExcepcion(guardia, usuario, incidente);
        }

        incidente.setEstado(nuevoEstado);

        // Terminada la atención, la excepción ya se usó: el control vuelve a ser obligatorio
        if (nuevoEstado == EstadoIncidente.FINALIZADO) {
            liberarExcepcionDe(incidente);
        }

        if (nuevoEstado == EstadoIncidente.FINALIZADO
                || nuevoEstado == EstadoIncidente.RECHAZADO) {
            incidente.setFechaCierre(LocalDateTime.now());
        }

        Incidente guardado = incidenteRepository.save(incidente);
        if (nuevoEstado == EstadoIncidente.EN_PROCESO) {
            avisarAlDespachador(guardado, TipoNotificacion.INCIDENTE_ACEPTADO,
                    nombreDe(usuario) + " aceptó el incidente " + numero(guardado) + " y va en camino.");
        } else if (nuevoEstado == EstadoIncidente.FINALIZADO) {
            avisarAlDespachador(guardado, TipoNotificacion.INCIDENTE_FINALIZADO,
                    nombreDe(usuario) + " finalizó el incidente " + numero(guardado) + ".");
        }
        return guardado;
    }

    /**
     * Para aceptar un incidente, el control del móvil de la guardia tiene que estar hecho o con una excepción guardada.
     * La excepción vale para un solo incidente: al aceptarlo queda atada a él y se anota el motivo en el incidente.
     */
    private void exigirControlOExcepcion(Guardia guardia, Usuario enfermero, Incidente incidente) {
        if (guardia == null) return;
        if (controlMovilRepository.existsByGuardia_IdAndEnfermero_Id(guardia.getId(), enfermero.getId())) return;
        String motivo = guardia.getMotivoExcepcionControl();
        if (motivo == null || motivo.isBlank()) {
            throw new ResourceConflictException(
                    "Completá el control del móvil o registrá una excepción en Inventario del móvil antes de aceptar el incidente");
        }
        if (guardia.getIncidenteExcepcionId() != null && !guardia.getIncidenteExcepcionId().equals(incidente.getId())) {
            throw new ResourceConflictException(
                    "La excepción ya se usó para otro incidente en curso. Completá el control del móvil antes de aceptar uno nuevo");
        }
        guardia.setIncidenteExcepcionId(incidente.getId());
        guardiaRepository.save(guardia);
        incidente.setMotivoExcepcionControl(motivo);
    }

    /** El incidente que usó la excepción dejó de estar en curso (finalizado, cancelado o reasignado): se da por usada. */
    private void liberarExcepcionDe(Incidente incidente) {
        if (incidente.getId() == null) return;
        guardiaRepository.findByIncidenteExcepcionId(incidente.getId()).ifPresent(guardia -> {
            guardia.setMotivoExcepcionControl(null);
            guardia.setFechaExcepcionControl(null);
            guardia.setIncidenteExcepcionId(null);
            guardiaRepository.save(guardia);
        });
    }

    /**
     * Transiciones que el enfermero puede hacer con /estado:
     * PENDIENTE → EN_PROCESO (aceptar) y EN_PROCESO → FINALIZADO (solo con la llegada al lugar registrada).
     * Rechazar, reasignar y cancelar tienen sus propios endpoints.
     */
    static void validarTransicion(EstadoIncidente actual, EstadoIncidente nuevo) {
        boolean permitida = (actual == EstadoIncidente.PENDIENTE && nuevo == EstadoIncidente.EN_PROCESO)
                || (actual == EstadoIncidente.EN_PROCESO && nuevo == EstadoIncidente.FINALIZADO);
        if (permitida) {
            return;
        }
        String mensaje = switch (actual) {
            case FINALIZADO -> "El incidente ya se encuentra finalizado";
            case RECHAZADO -> "El incidente fue rechazado y no puede modificarse";
            case CANCELADO -> "El incidente fue cancelado y no puede modificarse";
            case PENDIENTE_REASIGNACION -> "El incidente está pendiente de reasignación por el despachador";
            default -> "No se puede pasar un incidente de " + actual + " a " + nuevo;
        };
        throw new ResourceConflictException(mensaje);
    }

    // ─── Atenciones del día (para tabla resumen del enfermero) ─

    public List<Incidente> atencionesDel(Usuario usuario) {
        LocalDateTime inicioDia = LocalDate.now().atStartOfDay();
        LocalDateTime finDia    = LocalDate.now().atTime(LocalTime.MAX);
        return incidenteRepository.findAtencionesDel(
                usuario.getUsername(), inicioDia, finDia);
    }

    /**
     * Fecha (UTC), prioridad, estado y número interno del móvil de un incidente: lo único que usan las
     * métricas del Asistente IA. {@code movil} es null si el incidente no tiene móvil.
     */
    public record IncidenteParaMetricas(LocalDateTime fecha, PrioridadIncidente prioridad, EstadoIncidente estado,
                                        String movil, String base, String despachador, String guardiaDespacho) {
        public IncidenteParaMetricas(LocalDateTime fecha, PrioridadIncidente prioridad, EstadoIncidente estado) {
            this(fecha, prioridad, estado, null, null);
        }

        public IncidenteParaMetricas(LocalDateTime fecha, PrioridadIncidente prioridad, EstadoIncidente estado,
                                     String movil, String base) {
            this(fecha, prioridad, estado, movil, base, null, null);
        }

        public IncidenteParaMetricas(LocalDateTime fecha, PrioridadIncidente prioridad, EstadoIncidente estado, String movil) {
            this(fecha, prioridad, estado, movil, null);
        }
    }

    /** Incidentes con fecha de asignación en [desde, hasta) — fechas en UTC. */
    @Transactional(readOnly = true)
    public List<IncidenteParaMetricas> listarParaMetricas(LocalDateTime desde, LocalDateTime hasta) {
        return incidenteRepository.listarParaMetricas(desde, hasta).stream()
                .map(fila -> {
                    String despachador = fila.length > 6 ? nombreCompleto((String) fila[5], (String) fila[6]) : null;
                    String guardia = despachador == null ? null : despachador + " · turno " + fila[7]
                            + " del " + ((LocalDateTime) fila[8]).atOffset(java.time.ZoneOffset.UTC)
                                    .atZoneSameInstant(com.sigem.backend.config.RelojConfig.ZONA_NEGOCIO)
                                    .format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
                    return new IncidenteParaMetricas((LocalDateTime) fila[0], (PrioridadIncidente) fila[1],
                            (EstadoIncidente) fila[2], (String) fila[3], fila.length > 4 ? (String) fila[4] : null,
                            despachador, guardia);
                })
                .toList();
    }

    private static String nombreCompleto(String nombre, String apellido) {
        String completo = ((nombre == null ? "" : nombre) + " " + (apellido == null ? "" : apellido)).trim();
        return completo.isEmpty() ? null : completo;
    }

    public Map<String, Object> getDashboardData(java.time.LocalDateTime start, java.time.LocalDateTime end) {
        List<Map<String, Object>> overTime = new ArrayList<>();
        for (Object[] row : incidenteRepository.countByDay(start, end)) {
            Object periodValue = row[0];
            LocalDateTime period;
            if (periodValue instanceof Timestamp timestamp) {
                period = timestamp.toLocalDateTime();
            } else if (periodValue instanceof LocalDateTime localDateTime) {
                period = localDateTime;
            } else if (periodValue instanceof java.sql.Date sqlDate) {
                period = sqlDate.toLocalDate().atStartOfDay();
            } else {
                continue;
            }
            Number count = (Number) row[1];
            overTime.add(Map.of(
                    "period", period.format(DateTimeFormatter.ofPattern("dd/MM")),
                    "count", count.intValue()
            ));
        }

        List<Map<String, Object>> vehicles = new ArrayList<>();
        for (Object[] row : incidenteRepository.countByVehicle(start, end)) {
            vehicles.add(Map.of(
                    "name", String.valueOf(row[0]),
                    "count", ((Number) row[1]).intValue()
            ));
        }

        List<Map<String, Object>> motives = new ArrayList<>();
        for (Object[] row : incidenteRepository.countByMotive(start, end)) {
            motives.add(Map.of(
                    "name", String.valueOf(row[0]),
                    "count", ((Number) row[1]).intValue()
            ));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("overTime", overTime);
        result.put("vehicles", vehicles);
        result.put("motives", motives);
        result.put("totalIncidents", incidenteRepository.countIncidentsInRange(start, end));
        result.put("activeVehicles", incidenteRepository.countActiveVehicles());
        result.put("vehiclesWithIncidents", incidenteRepository.countVehiclesWithIncidents(start, end));

        List<Object[]> topMotive = incidenteRepository.findTopMotive(start, end);
        result.put("mostFrequentMotive", topMotive.isEmpty() ? "N/A" : String.valueOf(topMotive.get(0)[0]));

        List<Object[]> peakDay = incidenteRepository.findPeakDay(start, end);
        if (!peakDay.isEmpty()) {
            Object dayValue = peakDay.get(0)[0];
            result.put("peakIncidentDay", dayValue instanceof java.sql.Timestamp ts ? ts.toLocalDateTime().toLocalDate().toString() : String.valueOf(dayValue));
        } else {
            result.put("peakIncidentDay", "N/A");
        }

        result.put("averageIncidentsPerDay", calculateAveragePerDay(overTime, start, end));
        return result;
    }

    public Map<String, Object> getGlobalMetrics() {
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("totalIncidents", incidenteRepository.count());
        metrics.put("incidentsByPriority", mapCounts(incidenteRepository.countByPriority()));
        metrics.put("incidentsByStatus", mapCounts(incidenteRepository.countByStatus()));
        return metrics;
    }

    private Map<String, Long> mapCounts(List<Object[]> rows) {
        Map<String, Long> mapped = new LinkedHashMap<>();
        for (Object[] row : rows) {
            String key = String.valueOf(row[0]);
            Long count = row[1] instanceof Number ? ((Number) row[1]).longValue() : 0L;
            mapped.put(key, count);
        }
        return mapped;
    }

    private double calculateAveragePerDay(List<Map<String, Object>> overTime, java.time.LocalDateTime start, java.time.LocalDateTime end) {
        if (overTime.isEmpty()) return 0;
        // Sin rango (filtro limpio) se promedia sobre los días que tuvieron incidentes.
        long daysCount = (start == null || end == null)
                ? overTime.size()
                : java.time.Duration.between(start, end).toDays() + 1;
        if (daysCount <= 0) daysCount = overTime.size();
        int total = overTime.stream().mapToInt(item -> ((Number) item.get("count")).intValue()).sum();
        return daysCount == 0 ? 0 : Math.round((total / (double) daysCount) * 100.0) / 100.0;
    }

    // ─── Validación de creación ───────────────────────────────

    private void validarCreacion(IncidenteCreateDTO dto) {
        if (dto.getGuardiaId() == null)
            throw new IllegalArgumentException("Debe seleccionar una guardia activa");
        if (dto.getUbicacion() == null || dto.getUbicacion().isBlank())
            throw new IllegalArgumentException("La ubicación es obligatoria");
        if (dto.getMotivo() == null || dto.getMotivo().isBlank())
            throw new IllegalArgumentException("El motivo es obligatorio");
        if (dto.getPrioridad() == null)
            throw new IllegalArgumentException("Debes seleccionar una prioridad");
    }
}