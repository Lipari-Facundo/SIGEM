package com.sigem.backend.service;

import com.sigem.backend.config.RelojConfig;
import com.sigem.backend.model.EquipoMedico;
import com.sigem.backend.model.EstadoEquipoMedico;
import com.sigem.backend.model.EstadoReposicion;
import com.sigem.backend.model.SolicitudReposicion;
import com.sigem.backend.model.StockDepositoCentral;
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

    public TableroService(StockDepositoCentralRepository stockRepository,
                          SolicitudReposicionRepository solicitudRepository,
                          EquipoMedicoRepository equipoRepository) {
        this.stockRepository = stockRepository;
        this.solicitudRepository = solicitudRepository;
        this.equipoRepository = equipoRepository;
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
        List<StockDepositoCentral> stock = stockRepository.findByActivoTrueAndInsumoActivoTrueOrderByInsumoCategoriaAscInsumoNombreAsc();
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
        List<SolicitudReposicion> enRango = solicitudRepository.findAll().stream()
                .filter(s -> s.getFecha() != null)
                .filter(s -> desde == null || !s.getFecha().isBefore(desde))
                .filter(s -> hasta == null || s.getFecha().isBefore(hasta))
                .toList();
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

    // ─── Equipos médicos (estado actual) ─────────────────────────────────

    private Map<String, Object> resumenEquipos() {
        List<EquipoMedico> equipos = equipoRepository.findAll();
        Map<String, Long> porEstado = equipos.stream()
                .map(e -> estadoNormalizado(e.getEstado()))
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(e -> e, LinkedHashMap::new, Collectors.counting()));

        List<Map<String, Object>> fueraDeServicio = equipos.stream()
                .filter(e -> {
                    String estado = estadoNormalizado(e.getEstado());
                    return "EN_MANTENIMIENTO".equals(estado) || "AVERIADO".equals(estado);
                })
                .sorted(Comparator.comparing(EquipoMedico::getNombre, Comparator.nullsLast(String::compareToIgnoreCase)))
                .map(e -> {
                    Map<String, Object> fila = new LinkedHashMap<>();
                    fila.put("nombre", e.getNombre());
                    fila.put("numeroSerie", e.getNumeroSerie());
                    fila.put("estado", estadoNormalizado(e.getEstado()));
                    return fila;
                })
                .toList();

        Map<String, Object> resumen = new LinkedHashMap<>();
        resumen.put("total", equipos.size());
        resumen.put("porEstado", porEstado);
        resumen.put("fueraDeServicio", fueraDeServicio);
        return resumen;
    }

    /** El estado histórico MANTENIMIENTO se informa junto con EN_MANTENIMIENTO. */
    private static String estadoNormalizado(EstadoEquipoMedico estado) {
        if (estado == null) return null;
        return "MANTENIMIENTO".equals(estado.name()) ? "EN_MANTENIMIENTO" : estado.name();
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
