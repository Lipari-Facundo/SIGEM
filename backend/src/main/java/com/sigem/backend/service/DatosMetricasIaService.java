package com.sigem.backend.service;

import com.sigem.backend.model.StockDepositoCentral;
import com.sigem.backend.repository.AsignacionEquipoRepository;
import com.sigem.backend.repository.ControlMovilRepository;
import com.sigem.backend.repository.GuardiaRepository;
import com.sigem.backend.repository.IncidenteHistorialAsignacionRepository;
import com.sigem.backend.repository.MantenimientoEquipoRepository;
import com.sigem.backend.repository.IncidenteRepository;
import com.sigem.backend.repository.MovilInsumoRepository;
import com.sigem.backend.repository.MovimientoDepositoCentralRepository;
import com.sigem.backend.repository.SolicitudReposicionItemRepository;
import com.sigem.backend.repository.SolicitudReposicionRepository;
import com.sigem.backend.repository.StockDepositoCentralRepository;
import com.sigem.backend.repository.StockEstandarMovilRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Datos de origen de las métricas del Asistente IA que no salen del Tablero: guardias, stock por insumo,
 * movimientos del depósito, asignaciones de incidentes, controles de móvil y mantenimientos. Solo códigos,
 * fechas y cantidades: ningún texto libre, motivo ni dato de pacientes o del personal.
 */
@Service
public class DatosMetricasIaService {

    public record CierreGuardiaParaMetricas(LocalDateTime inicio, String estado, boolean turnoExcedido,
                                            boolean cierreAutomatico, String tipo, String turno, String rol, String movil) {
        public CierreGuardiaParaMetricas(LocalDateTime inicio, String estado, boolean turnoExcedido,
                                         boolean cierreAutomatico, String tipo, String turno, String rol) {
            this(inicio, estado, turnoExcedido, cierreAutomatico, tipo, turno, rol, null);
        }
    }

    public record StockInsumoParaMetricas(String insumo, String categoria, int actual, int minimo) {}

    public record MovimientoDepositoParaMetricas(LocalDateTime fecha, String tipo, String categoria, String insumo,
                                                 long cantidad) {}

    public record AsignacionParaMetricas(LocalDateTime fecha, String tipo, String movil) {}

    public record ControlParaMetricas(LocalDateTime fecha, String resultado, String movil, long faltantes) {}

    public record MantenimientoParaMetricas(LocalDate fecha, String tipo, String tipoEquipo) {}

    public record TiempoIncidenteParaMetricas(LocalDateTime asignacion, LocalDateTime llegada, LocalDateTime cierre,
                                              String prioridad, String estado, String movil, String base) {}

    public record GestionReposicionParaMetricas(LocalDateTime pedido, LocalDateTime gestion, String estado,
                                                boolean interna, String movil, String prioridad) {}

    public record ItemReposicionParaMetricas(LocalDateTime pedido, String estado, boolean interna, String movil,
                                             String prioridad, String categoria, long solicitada, long entregada) {}

    public record EstandarParaMetricas(String tipoMovil, Long insumoId, String insumo, String categoria, int recomendada) {}

    public record InventarioParaMetricas(Long movilId, Long insumoId, int actual) {}

    public record GuardiaActivaParaMetricas(String tipo, String turno, String movil) {}

    public record EquipoAsignadoParaMetricas(String movil, String tipo, String tipoNombre, String estado) {}

    private final GuardiaRepository guardiaRepository;
    private final StockDepositoCentralRepository stockRepository;
    private final MovimientoDepositoCentralRepository movimientoRepository;
    private final IncidenteHistorialAsignacionRepository asignacionRepository;
    private final ControlMovilRepository controlRepository;
    private final MantenimientoEquipoRepository mantenimientoRepository;
    private final IncidenteRepository incidenteRepository;
    private final SolicitudReposicionRepository solicitudRepository;
    private final SolicitudReposicionItemRepository itemRepository;
    private final StockEstandarMovilRepository estandarRepository;
    private final MovilInsumoRepository movilInsumoRepository;
    private final AsignacionEquipoRepository asignacionEquipoRepository;

    public DatosMetricasIaService(GuardiaRepository guardiaRepository, StockDepositoCentralRepository stockRepository,
                                  MovimientoDepositoCentralRepository movimientoRepository,
                                  IncidenteHistorialAsignacionRepository asignacionRepository,
                                  ControlMovilRepository controlRepository,
                                  MantenimientoEquipoRepository mantenimientoRepository,
                                  IncidenteRepository incidenteRepository,
                                  SolicitudReposicionRepository solicitudRepository,
                                  SolicitudReposicionItemRepository itemRepository,
                                  StockEstandarMovilRepository estandarRepository,
                                  MovilInsumoRepository movilInsumoRepository,
                                  AsignacionEquipoRepository asignacionEquipoRepository) {
        this.estandarRepository = estandarRepository;
        this.movilInsumoRepository = movilInsumoRepository;
        this.asignacionEquipoRepository = asignacionEquipoRepository;
        this.incidenteRepository = incidenteRepository;
        this.solicitudRepository = solicitudRepository;
        this.itemRepository = itemRepository;
        this.guardiaRepository = guardiaRepository;
        this.stockRepository = stockRepository;
        this.movimientoRepository = movimientoRepository;
        this.asignacionRepository = asignacionRepository;
        this.controlRepository = controlRepository;
        this.mantenimientoRepository = mantenimientoRepository;
    }

    /** Guardias que empezaron en [desde, hasta) (UTC), activas o finalizadas. */
    @Transactional(readOnly = true)
    public List<CierreGuardiaParaMetricas> listarCierresDeGuardia(LocalDateTime desde, LocalDateTime hasta) {
        return guardiaRepository.listarCierresParaMetricas(desde, hasta).stream()
                .map(f -> new CierreGuardiaParaMetricas((LocalDateTime) f[0], nombre(f[1]), Boolean.TRUE.equals(f[2]),
                        Boolean.TRUE.equals(f[3]), nombre(f[4]), (String) f[5], nombre(f[6]), f.length > 7 ? (String) f[7] : null))
                .toList();
    }

    /** Stock actual y mínimo de cada insumo activo del depósito central. */
    @Transactional(readOnly = true)
    public List<StockInsumoParaMetricas> listarStockPorInsumo() {
        return stockRepository.findByActivoTrueAndInsumoActivoTrueOrderByInsumoCategoriaAscInsumoNombreAsc().stream()
                .filter(s -> s.getInsumo() != null)
                .map(DatosMetricasIaService::stockDe)
                .toList();
    }

    private static StockInsumoParaMetricas stockDe(StockDepositoCentral s) {
        return new StockInsumoParaMetricas(s.getInsumo().getNombre(), nombre(s.getInsumo().getCategoria()),
                s.getCantidadActual() == null ? 0 : s.getCantidadActual(),
                s.getCantidadMinima() == null ? 0 : s.getCantidadMinima());
    }

    /** Movimientos del depósito central en [desde, hasta) (UTC). */
    @Transactional(readOnly = true)
    public List<MovimientoDepositoParaMetricas> listarMovimientosDeposito(LocalDateTime desde, LocalDateTime hasta) {
        return movimientoRepository.listarParaMetricas(desde, hasta).stream()
                .map(f -> new MovimientoDepositoParaMetricas((LocalDateTime) f[0], nombre(f[1]), nombre(f[2]),
                        (String) f[3], f[4] == null ? 0 : ((Number) f[4]).longValue()))
                .toList();
    }

    /** Asignaciones, rechazos, reasignaciones y cancelaciones de incidentes en [desde, hasta) (UTC). */
    @Transactional(readOnly = true)
    public List<AsignacionParaMetricas> listarAsignaciones(LocalDateTime desde, LocalDateTime hasta) {
        return asignacionRepository.listarParaMetricas(desde, hasta).stream()
                .map(f -> new AsignacionParaMetricas((LocalDateTime) f[0], nombre(f[1]), (String) f[2]))
                .toList();
    }

    /** Controles de móvil en [desde, hasta) (UTC). */
    @Transactional(readOnly = true)
    public List<ControlParaMetricas> listarControles(LocalDateTime desde, LocalDateTime hasta) {
        return controlRepository.listarParaMetricas(desde, hasta).stream()
                .map(f -> new ControlParaMetricas((LocalDateTime) f[0], nombre(f[1]), (String) f[2],
                        f[3] == null ? 0 : ((Number) f[3]).longValue()))
                .toList();
    }

    /** Mantenimientos de equipos realizados entre {@code desde} y {@code hasta}, ambos inclusive. */
    @Transactional(readOnly = true)
    public List<MantenimientoParaMetricas> listarMantenimientos(LocalDate desde, LocalDate hasta) {
        return mantenimientoRepository.listarParaMetricas(desde, hasta).stream()
                .map(f -> new MantenimientoParaMetricas((LocalDate) f[0], nombre(f[1]), (String) f[2]))
                .toList();
    }

    /** Tiempos de los incidentes asignados en [desde, hasta) (UTC). */
    @Transactional(readOnly = true)
    public List<TiempoIncidenteParaMetricas> listarTiemposIncidentes(LocalDateTime desde, LocalDateTime hasta) {
        return incidenteRepository.listarTiemposParaMetricas(desde, hasta).stream()
                .map(f -> new TiempoIncidenteParaMetricas((LocalDateTime) f[0], (LocalDateTime) f[1], (LocalDateTime) f[2],
                        nombre(f[3]), nombre(f[4]), (String) f[5], (String) f[6]))
                .toList();
    }

    /** Solicitudes de reposición pedidas en [desde, hasta) (UTC), con su última gestión. */
    @Transactional(readOnly = true)
    public List<GestionReposicionParaMetricas> listarGestionReposiciones(LocalDateTime desde, LocalDateTime hasta) {
        return solicitudRepository.listarGestionParaMetricas(desde, hasta).stream()
                .map(f -> new GestionReposicionParaMetricas((LocalDateTime) f[0], (LocalDateTime) f[1], nombre(f[2]),
                        Boolean.TRUE.equals(f[3]), (String) f[4], nombre(f[5])))
                .toList();
    }

    /** Ítems de las solicitudes pedidas en [desde, hasta) (UTC): unidades pedidas y entregadas. */
    @Transactional(readOnly = true)
    public List<ItemReposicionParaMetricas> listarItemsReposicion(LocalDateTime desde, LocalDateTime hasta) {
        return itemRepository.listarParaMetricas(desde, hasta).stream()
                .map(f -> new ItemReposicionParaMetricas((LocalDateTime) f[0], nombre(f[1]), Boolean.TRUE.equals(f[2]),
                        (String) f[3], nombre(f[4]), nombre(f[5]), numero(f[6]), numero(f[7])))
                .toList();
    }

    /** Stock estándar vigente de cada tipo de móvil (sin equipos reutilizables). */
    @Transactional(readOnly = true)
    public List<EstandarParaMetricas> listarStockEstandar() {
        return estandarRepository.listarParaMetricas().stream()
                .map(f -> new EstandarParaMetricas(nombre(f[0]), (Long) f[1], (String) f[2], nombre(f[3]), (int) numero(f[4])))
                .toList();
    }

    /** Cantidad actual de cada insumo cargado en cada móvil. */
    @Transactional(readOnly = true)
    public List<InventarioParaMetricas> listarInventarioMoviles() {
        return movilInsumoRepository.listarParaMetricas().stream()
                .map(f -> new InventarioParaMetricas((Long) f[0], (Long) f[1], (int) numero(f[2])))
                .toList();
    }

    /** Guardias activas en este momento, sin datos del personal. */
    @Transactional(readOnly = true)
    public List<GuardiaActivaParaMetricas> listarGuardiasActivas() {
        return guardiaRepository.listarActivasParaMetricas().stream()
                .map(f -> new GuardiaActivaParaMetricas(nombre(f[0]), (String) f[1], (String) f[2]))
                .toList();
    }

    /** Equipos médicos asignados hoy a un móvil. */
    @Transactional(readOnly = true)
    public List<EquipoAsignadoParaMetricas> listarEquiposAsignados() {
        return asignacionEquipoRepository.listarVigentesParaMetricas().stream()
                .map(f -> new EquipoAsignadoParaMetricas((String) f[0], (String) f[1], (String) f[2], nombre(f[3])))
                .toList();
    }

    private static long numero(Object valor) {
        return valor == null ? 0 : ((Number) valor).longValue();
    }

    private static String nombre(Object valor) {
        if (valor == null) return null;
        return valor instanceof Enum<?> e ? e.name() : valor.toString();
    }
}
