package com.sigem.backend.service;

import com.sigem.backend.config.RelojConfig;
import com.sigem.backend.model.AsignacionEquipo;
import com.sigem.backend.model.EquipoMedico;
import com.sigem.backend.model.EstadoEquipoMedico;
import com.sigem.backend.model.EstadoReposicion;
import com.sigem.backend.model.SolicitudReposicion;
import com.sigem.backend.model.StockDepositoCentral;
import com.sigem.backend.model.CategoriaInsumo;
import com.sigem.backend.repository.AsignacionEquipoRepository;
import com.sigem.backend.repository.ConsumoInsumoRepository;
import com.sigem.backend.repository.GuardiaRepository;
import com.sigem.backend.repository.UsuarioRepository;
import com.sigem.backend.model.Rol;
import com.sigem.backend.model.TipoGuardia;
import com.sigem.backend.repository.EquipoMedicoRepository;
import com.sigem.backend.repository.SolicitudReposicionRepository;
import com.sigem.backend.repository.StockDepositoCentralRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Resumen de solo lectura para el Tablero gerencial (DIR y ADM): totales de insumos, reposiciones y
 * equipos médicos, sin exponer los listados operativos completos.
 */
@Service
public class TableroService {


    private final StockDepositoCentralRepository stockRepository;
    private final SolicitudReposicionRepository solicitudRepository;
    private final EquipoMedicoRepository equipoRepository;
    private final AsignacionEquipoRepository asignacionRepository;
    private final ConsumoInsumoRepository consumoRepository;
    private final GuardiaRepository guardiaRepository;
    private final UsuarioRepository usuarioRepository;

    public TableroService(StockDepositoCentralRepository stockRepository,
                          SolicitudReposicionRepository solicitudRepository,
                          EquipoMedicoRepository equipoRepository,
                          AsignacionEquipoRepository asignacionRepository,
                          ConsumoInsumoRepository consumoRepository,
                          GuardiaRepository guardiaRepository,
                          UsuarioRepository usuarioRepository) {
        this.stockRepository = stockRepository;
        this.solicitudRepository = solicitudRepository;
        this.equipoRepository = equipoRepository;
        this.asignacionRepository = asignacionRepository;
        this.consumoRepository = consumoRepository;
        this.guardiaRepository = guardiaRepository;
        this.usuarioRepository = usuarioRepository;
    }

    /** {@code desde}/{@code hasta} son días en hora de Argentina; null = sin límite. */
    @Transactional(readOnly = true)
    public Map<String, Object> resumen(LocalDate desde, LocalDate hasta) {
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new IllegalArgumentException("La fecha desde no puede ser posterior a la fecha hasta");
        }
        Map<String, Object> resultado = new LinkedHashMap<>();
        resultado.put("insumos", resumenInsumos());
        resultado.put("reposiciones", resumenReposiciones(inicioUtc(desde), finUtc(hasta)));
        resultado.put("equipos", resumenEquipos());
        return resultado;
    }

    // ─── Insumos del depósito central (estado actual) ────────────────────

    private Map<String, Object> resumenInsumos() {
        List<StockDepositoCentral> stock = stockActivo();
        List<StockDepositoCentral> bajos = stock.stream()
                .filter(s -> valor(s.getCantidadActual()) <= valor(s.getCantidadMinima()))
                .sorted(Comparator.comparingInt((StockDepositoCentral s) -> valor(s.getCantidadActual()) - valor(s.getCantidadMinima()))
                        .thenComparing(s -> s.getInsumo().getNombre(), Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();

        List<Map<String, Object>> criticos = bajos.stream().map(s -> {
            Map<String, Object> fila = new LinkedHashMap<>();
            fila.put("nombre", s.getInsumo().getNombre());
            fila.put("categoria", s.getInsumo().getCategoria() == null ? null : s.getInsumo().getCategoria().name());
            fila.put("actual", valor(s.getCantidadActual()));
            fila.put("minimo", valor(s.getCantidadMinima()));
            fila.put("faltan", Math.max(valor(s.getCantidadMinima()) - valor(s.getCantidadActual()), 0));
            return fila;
        }).toList();

        Map<String, Object> insumos = new LinkedHashMap<>();
        insumos.put("totalInsumos", stock.size());
        insumos.put("bajoMinimo", bajos.size());
        insumos.put("sinStock", (int) stock.stream().filter(s -> valor(s.getCantidadActual()) <= 0).count());
        insumos.put("criticos", criticos);
        return insumos;
    }

    // ─── Pedidos de reposición (en el rango) ──────────────────────────────

    private Map<String, Object> resumenReposiciones(LocalDateTime desde, LocalDateTime hasta) {
        List<SolicitudReposicion> enRango = solicitudesEnRango(desde, hasta);
        List<SolicitudReposicion> moviles = enRango.stream().filter(s -> !s.isEsInterna()).toList();
        List<SolicitudReposicion> internas = enRango.stream().filter(SolicitudReposicion::isEsInterna).toList();

        // Tiempo de atención: desde el pedido hasta que el coordinador lo completó (pedidos de móviles).
        double horasPromedio = moviles.stream()
                .filter(s -> s.getEstado() == EstadoReposicion.COMPLETADA && s.getFechaUltimaGestion() != null)
                .mapToLong(s -> Duration.between(s.getFecha(), s.getFechaUltimaGestion()).toMinutes())
                .filter(minutos -> minutos >= 0)
                .average()
                .stream().map(minutos -> Math.round(minutos / 6.0) / 10.0)
                .findFirst().orElse(0);

        Map<String, Object> reposiciones = new LinkedHashMap<>();
        reposiciones.put("totalMoviles", moviles.size());
        reposiciones.put("movilesPorEstado", contarPorEstado(moviles));
        reposiciones.put("totalInternas", internas.size());
        reposiciones.put("internasPorEstado", contarPorEstado(internas));
        reposiciones.put("horasPromedioAtencion", horasPromedio);
        return reposiciones;
    }

    private static Map<String, Long> contarPorEstado(List<SolicitudReposicion> solicitudes) {
        Map<String, Long> conteo = new LinkedHashMap<>();
        for (EstadoReposicion estado : EstadoReposicion.values()) {
            long cantidad = solicitudes.stream().filter(s -> s.getEstado() == estado).count();
            if (cantidad > 0) conteo.put(estado.name(), cantidad);
        }
        return conteo;
    }

    private List<StockDepositoCentral> stockActivo() {
        return stockRepository.findByActivoTrueAndInsumoActivoTrueOrderByInsumoCategoriaAscInsumoNombreAsc();
    }

    private List<SolicitudReposicion> solicitudesEnRango(LocalDateTime desde, LocalDateTime hasta) {
        return solicitudRepository.findAll().stream()
                .filter(s -> s.getFecha() != null)
                .filter(s -> desde == null || !s.getFecha().isBefore(desde))
                .filter(s -> hasta == null || s.getFecha().isBefore(hasta))
                .toList();
    }

    // ─── Fuentes de las métricas del Asistente IA (solo agregables, sin nombres) ─

    /** Situación de stock de un insumo del depósito: SIN_STOCK, BAJO_MINIMO o SUFICIENTE. */
    public record StockParaMetricas(String categoria, String situacion) {}

    public record ConsumoParaMetricas(LocalDateTime fecha, String categoria, String insumo, long unidades, String movil) {
        public ConsumoParaMetricas(LocalDateTime fecha, String categoria, long unidades) {
            this(fecha, categoria, null, unidades, null);
        }

        public ConsumoParaMetricas(LocalDateTime fecha, String categoria, String insumo, long unidades) {
            this(fecha, categoria, insumo, unidades, null);
        }
    }

    public record ReposicionParaMetricas(LocalDateTime fecha, String estado, boolean interna, String movil, String prioridad) {
        public ReposicionParaMetricas(LocalDateTime fecha, String estado, boolean interna) {
            this(fecha, estado, interna, null, null);
        }
    }

    /** Un insumo activo del depósito: para que los rankings muestren también los que no tuvieron consumo. */
    public record InsumoParaMetricas(String insumo, String categoria) {}

    /** Una persona activa que hace guardias (ENF, JEF o DES): para mostrar también a quien no tuvo guardias. */
    public record PersonaParaMetricas(String usuario, String persona, String rol) {}

    @Transactional(readOnly = true)
    public List<InsumoParaMetricas> listarInsumosParaMetricas() {
        return stockActivo().stream()
                .filter(s -> s.getInsumo() != null)
                .map(s -> new InsumoParaMetricas(s.getInsumo().getNombre(),
                        s.getInsumo().getCategoria() == null ? null : s.getInsumo().getCategoria().name()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PersonaParaMetricas> listarPersonalParaMetricas() {
        return java.util.stream.Stream.of(Rol.ENF, Rol.JEF, Rol.DES)
                .flatMap(rol -> usuarioRepository.findByRolOrderByApellidoAscNombreAsc(rol).stream())
                .filter(u -> u.isActivo())
                .map(u -> {
                    String persona = (Objects.toString(u.getNombre(), "") + " " + Objects.toString(u.getApellido(), "")).trim();
                    return new PersonaParaMetricas(u.getUsername(), persona.isEmpty() ? u.getUsername() : persona, u.getRol().name());
                })
                .toList();
    }

    /** Una guardia finalizada: {@code usuario} sirve solo para agrupar y no se le envía a la IA. */
    public record GuardiaParaMetricas(LocalDateTime inicio, String usuario, String persona, String rol, String tipo, long horas,
                                      String turno, String movil) {
        public GuardiaParaMetricas(LocalDateTime inicio, String usuario, String persona, String rol, String tipo, long horas) {
            this(inicio, usuario, persona, rol, tipo, horas, null, null);
        }

        public GuardiaParaMetricas(LocalDateTime inicio, String usuario, String persona, String rol, String tipo, long horas,
                                   String turno) {
            this(inicio, usuario, persona, rol, tipo, horas, turno, null);
        }
    }

    /**
     * Guardias finalizadas que empezaron en [desde, hasta) (UTC), con sus horas redondeadas. Las activas no
     * cuentan todavía: sus horas se suman cuando terminan.
     */
    @Transactional(readOnly = true)
    public List<GuardiaParaMetricas> listarGuardiasParaMetricas(LocalDateTime desde, LocalDateTime hasta) {
        return guardiaRepository.listarParaMetricas(desde, hasta).stream()
                .filter(fila -> fila[0] != null && fila[1] != null && ((LocalDateTime) fila[1]).isAfter((LocalDateTime) fila[0]))
                .map(fila -> {
                    LocalDateTime inicio = (LocalDateTime) fila[0];
                    long minutos = Duration.between(inicio, (LocalDateTime) fila[1]).toMinutes();
                    String persona = (Objects.toString(fila[4], "") + " " + Objects.toString(fila[5], "")).trim();
                    return new GuardiaParaMetricas(inicio, (String) fila[3], persona.isEmpty() ? (String) fila[3] : persona,
                            fila[6] == null ? null : ((com.sigem.backend.model.Rol) fila[6]).name(),
                            fila[2] == null ? null : ((TipoGuardia) fila[2]).name(), Math.round(minutos / 60.0),
                            fila.length > 7 ? (String) fila[7] : null, fila.length > 8 ? (String) fila[8] : null);
                })
                .toList();
    }

    /** Mismo criterio que el Tablero: bajo mínimo incluye lo que está justo en el mínimo. */
    @Transactional(readOnly = true)
    public List<StockParaMetricas> listarStockParaMetricas() {
        return stockActivo().stream().map(s -> {
            int actual = valor(s.getCantidadActual());
            String situacion = actual <= 0 ? "SIN_STOCK"
                    : actual <= valor(s.getCantidadMinima()) ? "BAJO_MINIMO" : "SUFICIENTE";
            CategoriaInsumo categoria = s.getInsumo() == null ? null : s.getInsumo().getCategoria();
            return new StockParaMetricas(categoria == null ? null : categoria.name(), situacion);
        }).toList();
    }

    /** {@code desde}/{@code hasta} en UTC, hasta exclusivo. */
    @Transactional(readOnly = true)
    public List<ConsumoParaMetricas> listarConsumosParaMetricas(LocalDateTime desde, LocalDateTime hasta) {
        return consumoRepository.listarParaMetricas(desde, hasta).stream()
                .map(fila -> new ConsumoParaMetricas((LocalDateTime) fila[0],
                        fila[1] == null ? null : ((CategoriaInsumo) fila[1]).name(),
                        (String) fila[2],
                        fila[3] == null ? 0 : ((Number) fila[3]).longValue(),
                        fila.length > 4 ? (String) fila[4] : null))
                .toList();
    }

    /** {@code desde}/{@code hasta} en UTC, hasta exclusivo. */
    @Transactional(readOnly = true)
    public List<ReposicionParaMetricas> listarReposicionesParaMetricas(LocalDateTime desde, LocalDateTime hasta) {
        return solicitudesEnRango(desde, hasta).stream()
                .map(s -> new ReposicionParaMetricas(s.getFecha(), s.getEstado() == null ? null : s.getEstado().name(), s.isEsInterna(),
                        s.getMovil() == null ? null : s.getMovil().getNumeroInterno(),
                        s.getPrioridad() == null ? null : s.getPrioridad().name()))
                .toList();
    }

    // ─── Equipos médicos (estado actual) ─────────────────────────────────

    /** Tipos que maneja el módulo de Equipos médicos: los demás registros son anteriores y no se muestran. */
    public static final Set<String> TIPOS_EQUIPO = Set.of("ELECTROCARDIOGRAFO", "CARDIODESFIBRILADOR", "RESPIRADOR");
    /** Los mismos 5 estados (y en el mismo orden) que el filtro de la pantalla de Equipos médicos. */
    public static final List<String> ESTADOS_EQUIPO = List.of("OPERATIVO", "DISPONIBLE", "MANTENIMIENTO", "AVERIADO", "BAJA");

    /** Tipo y estado unificado de un equipo médico, sin nombre ni número de serie (para el Asistente IA). */
    public record EquipoParaMetricas(String tipo, String estado) {}

    /** Un registro por equipo del módulo, con el mismo estado unificado que muestra el Tablero. */
    @Transactional(readOnly = true)
    public List<EquipoParaMetricas> listarEquiposParaMetricas() {
        List<EquipoMedico> equipos = equiposDelModulo();
        Set<Long> asignadosAMovil = idsAsignadosAMovil();
        return equipos.stream()
                .map(e -> new EquipoParaMetricas(e.getTipoEquipo().getCodigo(), estadoUnificado(e, asignadosAMovil)))
                .toList();
    }

    private List<EquipoMedico> equiposDelModulo() {
        return equipoRepository.findAll().stream()
                .filter(e -> e.getTipoEquipo() != null && TIPOS_EQUIPO.contains(e.getTipoEquipo().getCodigo()))
                .toList();
    }

    private Set<Long> idsAsignadosAMovil() {
        return asignacionRepository.findByActivoTrueOrderByFechaAsignacionDesc().stream()
                .map(AsignacionEquipo::getEquipo)
                .filter(Objects::nonNull)
                .map(EquipoMedico::getId)
                .collect(Collectors.toSet());
    }

    private Map<String, Object> resumenEquipos() {
        List<EquipoMedico> equipos = equiposDelModulo();
        Set<Long> asignadosAMovil = idsAsignadosAMovil();

        Map<String, Long> porEstado = new LinkedHashMap<>();
        ESTADOS_EQUIPO.forEach(estado -> porEstado.put(estado, 0L));
        equipos.forEach(e -> porEstado.merge(estadoUnificado(e, asignadosAMovil), 1L, Long::sum));

        List<Map<String, Object>> fueraDeServicio = equipos.stream()
                .filter(e -> {
                    String estado = estadoUnificado(e, asignadosAMovil);
                    return "MANTENIMIENTO".equals(estado) || "AVERIADO".equals(estado);
                })
                .sorted(Comparator.comparing(EquipoMedico::getNombre, Comparator.nullsLast(String::compareToIgnoreCase)))
                .map(e -> {
                    Map<String, Object> fila = new LinkedHashMap<>();
                    fila.put("nombre", e.getNombre());
                    fila.put("numeroSerie", e.getNumeroSerie());
                    fila.put("estado", estadoUnificado(e, asignadosAMovil));
                    return fila;
                })
                .toList();

        Map<String, Object> resumen = new LinkedHashMap<>();
        resumen.put("total", equipos.size());
        resumen.put("porEstado", porEstado);
        resumen.put("fueraDeServicio", fueraDeServicio);
        return resumen;
    }

    /**
     * Misma regla que la pantalla de Equipos médicos: varios valores guardados significan lo mismo.
     * Operativo = asignado a un móvil · Disponible = funcionando en el depósito · Mantenimiento ·
     * Averiado (incluye "fuera de servicio") · Baja.
     */
    private static String estadoUnificado(EquipoMedico equipo, Set<Long> asignadosAMovil) {
        EstadoEquipoMedico estado = equipo.getEstado();
        if (estado == EstadoEquipoMedico.BAJA) return "BAJA";
        if (estado == EstadoEquipoMedico.EN_MANTENIMIENTO || estado == EstadoEquipoMedico.MANTENIMIENTO) return "MANTENIMIENTO";
        if (estado == EstadoEquipoMedico.AVERIADO || estado == EstadoEquipoMedico.FUERA_DE_SERVICIO) return "AVERIADO";
        return asignadosAMovil.contains(equipo.getId()) ? "OPERATIVO" : "DISPONIBLE";
    }

    // ─── Utilidades ──────────────────────────────────────────────────────

    private static int valor(Integer numero) {
        return numero == null ? 0 : numero;
    }

    /** Comienzo del día (hora de Argentina) expresado en UTC, como se guardan las fechas. */
    public static LocalDateTime inicioUtc(LocalDate dia) {
        return dia == null ? null
                : dia.atStartOfDay(RelojConfig.ZONA_NEGOCIO).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    /** Exclusivo: comienzo del día siguiente. */
    private static LocalDateTime finUtc(LocalDate dia) {
        return dia == null ? null : inicioUtc(dia.plusDays(1));
    }

    /** Inclusivo: último instante del día (hora de Argentina) en UTC, para consultas con {@code <=}. */
    public static LocalDateTime finInclusivoUtc(LocalDate dia) {
        return dia == null ? null : finUtc(dia).minusNanos(1000);
    }
}
