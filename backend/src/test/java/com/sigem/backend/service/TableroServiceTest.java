package com.sigem.backend.service;

import com.sigem.backend.model.CategoriaInsumo;
import com.sigem.backend.model.AsignacionEquipo;
import com.sigem.backend.model.EquipoMedico;
import com.sigem.backend.model.EstadoEquipoMedico;
import com.sigem.backend.model.EstadoReposicion;
import com.sigem.backend.model.Insumo;
import com.sigem.backend.model.SolicitudReposicion;
import com.sigem.backend.model.StockDepositoCentral;
import com.sigem.backend.model.TipoEquipoMedico;
import com.sigem.backend.repository.AsignacionEquipoRepository;
import com.sigem.backend.repository.ConsumoInsumoRepository;
import com.sigem.backend.repository.GuardiaRepository;
import com.sigem.backend.repository.UsuarioRepository;
import com.sigem.backend.repository.EquipoMedicoRepository;
import com.sigem.backend.repository.SolicitudReposicionRepository;
import com.sigem.backend.repository.StockDepositoCentralRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TableroServiceTest {

    @Mock private StockDepositoCentralRepository stockRepository;
    @Mock private SolicitudReposicionRepository solicitudRepository;
    @Mock private EquipoMedicoRepository equipoRepository;
    @Mock private AsignacionEquipoRepository asignacionRepository;
    @Mock private ConsumoInsumoRepository consumoRepository;
    @Mock private GuardiaRepository guardiaRepository;
    @Mock private UsuarioRepository usuarioRepository;

    private TableroService service;

    @BeforeEach
    void setUp() {
        service = new TableroService(stockRepository, solicitudRepository, equipoRepository, asignacionRepository, consumoRepository, guardiaRepository, usuarioRepository);
        lenient().when(stockRepository.findByActivoTrueAndInsumoActivoTrueOrderByInsumoCategoriaAscInsumoNombreAsc())
                .thenReturn(List.of(stock("Gasas", 0, 10), stock("Guantes", 4, 10), stock("Suero", 50, 10)));
    }

    private static StockDepositoCentral stock(String nombre, int actual, int minimo) {
        Insumo insumo = new Insumo();
        insumo.setNombre(nombre);
        insumo.setCategoria(CategoriaInsumo.values()[0]);
        StockDepositoCentral s = new StockDepositoCentral();
        s.setInsumo(insumo);
        s.setCantidadActual(actual);
        s.setCantidadMinima(minimo);
        return s;
    }

    private static EquipoMedico equipo(long id, String tipo, String serie, EstadoEquipoMedico estado) {
        EquipoMedico e = new EquipoMedico();
        e.setId(id);
        e.setNombre(tipo == null ? "Electrocardiograma" : tipo);
        e.setTipoEquipo(tipo == null ? null : new TipoEquipoMedico(tipo, tipo));
        e.setNumeroSerie(serie);
        e.setEstado(estado);
        return e;
    }

    private static AsignacionEquipo asignacion(EquipoMedico equipo) {
        AsignacionEquipo a = new AsignacionEquipo();
        a.setEquipo(equipo);
        a.setActivo(true);
        return a;
    }

    private static SolicitudReposicion solicitud(boolean interna, EstadoReposicion estado, LocalDateTime fecha, LocalDateTime gestion) {
        SolicitudReposicion s = new SolicitudReposicion();
        s.setEsInterna(interna);
        s.setEstado(estado);
        s.setFecha(fecha);
        s.setFechaUltimaGestion(gestion);
        return s;
    }

    @Test
    @SuppressWarnings("unchecked")
    void cuentaInsumosBajoMinimoYSinStock() {
        lenient().when(solicitudRepository.findAll()).thenReturn(List.of());

        Map<String, Object> insumos = (Map<String, Object>) service.resumen(null, null).get("insumos");

        assertEquals(3, insumos.get("totalInsumos"));
        assertEquals(2, insumos.get("bajoMinimo"));
        assertEquals(1, insumos.get("sinStock"));
        List<Map<String, Object>> criticos = (List<Map<String, Object>>) insumos.get("criticos");
        assertEquals("Gasas", criticos.get(0).get("nombre"));
        assertEquals(10, criticos.get(0).get("faltan"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void filtraLasReposicionesPorRangoYCalculaElTiempoDeAtencion() {
        LocalDateTime dentro = LocalDateTime.of(2026, 12, 5, 10, 0);
        lenient().when(solicitudRepository.findAll()).thenReturn(List.of(
                solicitud(false, EstadoReposicion.COMPLETADA, dentro, dentro.plusHours(4)),
                solicitud(false, EstadoReposicion.PENDIENTE, dentro, null),
                solicitud(true, EstadoReposicion.PARCIAL, dentro, dentro.plusHours(1)),
                solicitud(false, EstadoReposicion.COMPLETADA, LocalDateTime.of(2026, 10, 1, 10, 0), null)));

        Map<String, Object> resumen = service.resumen(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7));
        Map<String, Object> reposiciones = (Map<String, Object>) resumen.get("reposiciones");

        assertEquals(2, reposiciones.get("totalMoviles"));
        assertEquals(1, reposiciones.get("totalInternas"));
        assertEquals(4.0, reposiciones.get("horasPromedioAtencion"));
        assertEquals(1L, ((Map<String, Long>) reposiciones.get("movilesPorEstado")).get("PENDIENTE"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void agrupaLosEquiposEnLosCincoEstadosDeLaPantallaDeEquiposMedicos() {
        lenient().when(solicitudRepository.findAll()).thenReturn(List.of());
        EquipoMedico enMovil = equipo(1, "CARDIODESFIBRILADOR", "CDF-2023-0001", EstadoEquipoMedico.FUNCIONANDO);
        lenient().when(equipoRepository.findAll()).thenReturn(List.of(
                enMovil,
                equipo(2, "CARDIODESFIBRILADOR", "CDF-2023-0002", EstadoEquipoMedico.FUNCIONANDO),
                equipo(3, "RESPIRADOR", "RSP-2022-0001", EstadoEquipoMedico.DISPONIBLE),
                equipo(4, "RESPIRADOR", "RSP-2022-0002", EstadoEquipoMedico.EN_MANTENIMIENTO),
                equipo(5, "ELECTROCARDIOGRAFO", "ECG-2021-0001", EstadoEquipoMedico.MANTENIMIENTO),
                equipo(6, "ELECTROCARDIOGRAFO", "ECG-2021-0002", EstadoEquipoMedico.FUERA_DE_SERVICIO),
                equipo(7, "ELECTROCARDIOGRAFO", "ECG-2021-0003", EstadoEquipoMedico.AVERIADO),
                equipo(8, "RESPIRADOR", "RSP-2022-0003", EstadoEquipoMedico.BAJA)));
        lenient().when(asignacionRepository.findByActivoTrueOrderByFechaAsignacionDesc())
                .thenReturn(List.of(asignacion(enMovil)));

        Map<String, Object> equipos = (Map<String, Object>) service.resumen(null, null).get("equipos");
        Map<String, Long> porEstado = (Map<String, Long>) equipos.get("porEstado");

        assertEquals(List.of("OPERATIVO", "DISPONIBLE", "MANTENIMIENTO", "AVERIADO", "BAJA"), List.copyOf(porEstado.keySet()));
        assertEquals(Map.of("OPERATIVO", 1L, "DISPONIBLE", 2L, "MANTENIMIENTO", 2L, "AVERIADO", 2L, "BAJA", 1L), porEstado);
        assertEquals(8, equipos.get("total"));
        assertEquals(4, ((List<?>) equipos.get("fueraDeServicio")).size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void noCuentaLosEquiposViejosSinTipoQueLaPantallaDeEquiposNoMuestra() {
        lenient().when(solicitudRepository.findAll()).thenReturn(List.of());
        lenient().when(equipoRepository.findAll()).thenReturn(List.of(
                equipo(1, "ELECTROCARDIOGRAFO", "ECG-2024-0011", EstadoEquipoMedico.EN_MANTENIMIENTO),
                equipo(2, null, "INS-313", EstadoEquipoMedico.EN_MANTENIMIENTO)));

        Map<String, Object> equipos = (Map<String, Object>) service.resumen(null, null).get("equipos");
        List<Map<String, Object>> fuera = (List<Map<String, Object>>) equipos.get("fueraDeServicio");

        assertEquals(1, equipos.get("total"));
        assertEquals(1, fuera.size());
        assertEquals("ECG-2024-0011", fuera.get(0).get("numeroSerie"));
    }

    // ─── Fuentes de las métricas del Asistente IA ────────────────────────

    @Test
    void elStockParaMetricasClasificaCadaInsumoSinNombres() {
        List<TableroService.StockParaMetricas> stock = service.listarStockParaMetricas();

        String categoria = CategoriaInsumo.values()[0].name();
        assertEquals(List.of(
                new TableroService.StockParaMetricas(categoria, "SIN_STOCK"),
                new TableroService.StockParaMetricas(categoria, "BAJO_MINIMO"),
                new TableroService.StockParaMetricas(categoria, "SUFICIENTE")), stock);
    }

    @Test
    void lasReposicionesParaMetricasSoloTraenLasDelRango() {
        LocalDateTime dentro = LocalDateTime.of(2026, 12, 5, 10, 0);
        when(solicitudRepository.findAll()).thenReturn(List.of(
                solicitud(true, EstadoReposicion.PARCIAL, dentro, null),
                solicitud(false, EstadoReposicion.COMPLETADA, LocalDateTime.of(2026, 10, 1, 10, 0), null)));

        List<TableroService.ReposicionParaMetricas> enRango = service.listarReposicionesParaMetricas(
                LocalDateTime.of(2026, 12, 1, 3, 0), LocalDateTime.of(2026, 12, 8, 3, 0));

        assertEquals(List.of(new TableroService.ReposicionParaMetricas(dentro, "PARCIAL", true, null, "NORMAL")), enRango);
    }

    @Test
    void losConsumosParaMetricasTraenFechaCategoriaYUnidades() {
        LocalDateTime fecha = LocalDateTime.of(2026, 12, 5, 10, 0);
        LocalDateTime desde = LocalDateTime.of(2026, 12, 1, 3, 0);
        LocalDateTime hasta = LocalDateTime.of(2026, 12, 8, 3, 0);
        List<Object[]> filas = new java.util.ArrayList<>();
        filas.add(new Object[]{fecha, CategoriaInsumo.MEDICACION, "Adrenalina", 3});
        filas.add(new Object[]{fecha, null, null, null});
        when(consumoRepository.listarParaMetricas(desde, hasta)).thenReturn(filas);

        assertEquals(List.of(
                new TableroService.ConsumoParaMetricas(fecha, "MEDICACION", "Adrenalina", 3),
                new TableroService.ConsumoParaMetricas(fecha, null, null, 0)),
                service.listarConsumosParaMetricas(desde, hasta));
    }

    @Test
    void lasGuardiasParaMetricasCuentanHorasRedondeadasDeLasFinalizadas() {
        LocalDateTime desde = LocalDateTime.of(2026, 12, 1, 3, 0);
        LocalDateTime hasta = LocalDateTime.of(2026, 12, 8, 3, 0);
        LocalDateTime inicio = LocalDateTime.of(2026, 12, 5, 10, 0);
        List<Object[]> filas = new java.util.ArrayList<>();
        filas.add(new Object[]{inicio, inicio.plusHours(11).plusMinutes(50), com.sigem.backend.model.TipoGuardia.MOVIL, "sperez", "Sofía", "Pérez", com.sigem.backend.model.Rol.ENF});
        filas.add(new Object[]{inicio, null, com.sigem.backend.model.TipoGuardia.CENTRAL, "lgomez", "Laura", "Gómez", com.sigem.backend.model.Rol.JEF});
        when(guardiaRepository.listarParaMetricas(desde, hasta)).thenReturn(filas);

        assertEquals(List.of(new TableroService.GuardiaParaMetricas(inicio, "sperez", "Sofía Pérez", "ENF", "MOVIL", 12)),
                service.listarGuardiasParaMetricas(desde, hasta));
    }
}
