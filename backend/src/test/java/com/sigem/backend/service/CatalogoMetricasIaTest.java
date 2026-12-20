package com.sigem.backend.service;

import com.sigem.backend.model.Movil;
import com.sigem.backend.model.TipoMovil;
import com.sigem.backend.model.EstadoMovil;

import com.sigem.backend.dto.ConsultaMetricaDTO;
import com.sigem.backend.dto.SeccionInformeDTO;
import com.sigem.backend.model.EstadoIncidente;
import com.sigem.backend.model.PrioridadIncidente;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogoMetricasIaTest {

    @Mock private IncidenteService incidenteService;
    @Mock private MovilService movilService;
    @Mock private TableroService tableroService;
    @Mock private DatosMetricasIaService datos;

    private CatalogoMetricasIa catalogo;

    /** 17/12/2026 12:00 en Argentina. */
    private final Clock reloj = Clock.fixed(Instant.parse("2026-12-17T15:00:00Z"), ZoneOffset.UTC);

    @BeforeEach
    void setUp() {
        catalogo = new CatalogoMetricasIa(incidenteService, movilService, tableroService, datos, reloj);
    }

    private static ConsultaMetricaDTO consulta(String metrica, List<String> agruparPor, Map<String, String> filtros,
                                               LocalDate desde, LocalDate hasta) {
        ConsultaMetricaDTO dto = new ConsultaMetricaDTO();
        dto.setMetrica(metrica);
        dto.setAgruparPor(agruparPor);
        dto.setFiltros(filtros);
        dto.setDesde(desde);
        dto.setHasta(hasta);
        return dto;
    }

    private static IncidenteService.IncidenteParaMetricas enMovil(String movil) {
        return new IncidenteService.IncidenteParaMetricas(LocalDateTime.parse("2026-12-10T15:00"),
                PrioridadIncidente.ALTA, EstadoIncidente.FINALIZADO, movil);
    }

    private static IncidenteService.IncidenteParaMetricas incidente(String fechaUtc, PrioridadIncidente prioridad,
                                                                    EstadoIncidente estado) {
        return new IncidenteService.IncidenteParaMetricas(LocalDateTime.parse(fechaUtc), prioridad, estado);
    }

    private static List<IncidenteService.IncidenteParaMetricas> repetir(int veces, IncidenteService.IncidenteParaMetricas i) {
        List<IncidenteService.IncidenteParaMetricas> lista = new ArrayList<>();
        for (int n = 0; n < veces; n++) lista.add(i);
        return lista;
    }

    private SeccionInformeDTO tabla(ConsultaMetricaDTO consulta) {
        return catalogo.consultar(consulta, null, null).getTabla();
    }

    // ─── Catálogo ────────────────────────────────────────────────────────

    @Test
    void elCatalogoTieneMetricasConNombreYDescripcionEnEspanol() {
        assertTrue(catalogo.metricas().size() >= 8 && catalogo.metricas().size() <= 32);
        catalogo.metricas().forEach(m -> {
            assertTrue(m.nombre() != null && !m.nombre().isBlank(), m.id());
            assertTrue(m.descripcion() != null && !m.descripcion().isBlank(), m.id());
            assertTrue(!m.principales().isEmpty(), m.id());
        });
    }

    @Test
    void lasEtiquetasCubrenTodosLosValoresDeLosEstadosYPrioridades() {
        for (PrioridadIncidente p : PrioridadIncidente.values()) assertTrue(CatalogoMetricasIa.ETIQUETA_PRIORIDAD.containsKey(p.name()));
        for (EstadoIncidente e : EstadoIncidente.values()) assertTrue(CatalogoMetricasIa.ETIQUETA_ESTADO_INCIDENTE.containsKey(e.name()));
        for (com.sigem.backend.model.EstadoMovil e : com.sigem.backend.model.EstadoMovil.values()) {
            assertTrue(CatalogoMetricasIa.ETIQUETA_ESTADO_MOVIL.containsKey(e.name()));
        }
        assertEquals(java.util.Set.copyOf(TableroService.ESTADOS_EQUIPO), CatalogoMetricasIa.ETIQUETA_ESTADO_EQUIPO.keySet());
        assertEquals(TableroService.TIPOS_EQUIPO, CatalogoMetricasIa.ETIQUETA_TIPO_EQUIPO.keySet());
        for (com.sigem.backend.model.CategoriaInsumo c : com.sigem.backend.model.CategoriaInsumo.values()) {
            assertTrue(CatalogoMetricasIa.ETIQUETA_CATEGORIA_INSUMO.containsKey(c.name()), c.name());
        }
        for (com.sigem.backend.model.EstadoReposicion e : com.sigem.backend.model.EstadoReposicion.values()) {
            assertTrue(CatalogoMetricasIa.ETIQUETA_ESTADO_REPOSICION.containsKey(e.name()), e.name());
        }
    }

    // ─── incidentes_por_periodo ──────────────────────────────────────────

    @Test
    void incidentesPorPeriodoCuentaPorDiaEnHoraArgentinaConCifrasExactas() {
        List<IncidenteService.IncidenteParaMetricas> lista = new ArrayList<>();
        // 02/12 01:00 UTC es todavía 01/12 en Argentina.
        lista.addAll(repetir(3, incidente("2026-12-02T01:00:00", PrioridadIncidente.ALTA, EstadoIncidente.FINALIZADO)));
        lista.addAll(repetir(4, incidente("2026-12-02T15:00:00", PrioridadIncidente.BAJA, EstadoIncidente.FINALIZADO)));
        lista.add(incidente("2026-12-03T15:00:00", PrioridadIncidente.MEDIA, EstadoIncidente.PENDIENTE));
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(lista);

        SeccionInformeDTO tabla = tabla(consulta("incidentes_por_periodo", List.of("dia"), null,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3)));

        assertEquals(List.of("Día", "Cantidad"), tabla.getColumnas());
        assertEquals(List.of(
                List.of("01/12/2026", 3L),
                List.of("02/12/2026", 4L),
                List.of("03/12/2026", 1L)), tabla.getFilas());
        assertEquals(List.of("Total", 8L), tabla.getTotales());
        verify(incidenteService).listarParaMetricas(
                LocalDateTime.of(2026, 12, 1, 3, 0), LocalDateTime.of(2026, 12, 4, 3, 0));
    }

    @Test
    void incidentesPorPeriodoConDesgloseArmaUnaTablaCruzadaConTotales() {
        List<IncidenteService.IncidenteParaMetricas> lista = new ArrayList<>();
        lista.addAll(repetir(5, incidente("2026-12-01T15:00:00", PrioridadIncidente.ALTA, EstadoIncidente.FINALIZADO)));
        lista.addAll(repetir(3, incidente("2026-12-08T15:00:00", PrioridadIncidente.BAJA, EstadoIncidente.FINALIZADO)));
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(lista);

        SeccionInformeDTO tabla = tabla(consulta("incidentes_por_periodo", List.of("semana", "prioridad"), null,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10)));

        assertEquals(List.of("Semana", "Alta", "Baja", "Total"), tabla.getColumnas());
        assertEquals(List.of(
                List.of("Semana del 30/11/2026", 5L, 0L, 5L),
                List.of("Semana del 07/12/2026", 0L, 3L, 3L)), tabla.getFilas());
        assertEquals(List.of("Total", 5L, 3L, 8L), tabla.getTotales());
    }

    // ─── incidentes_por_prioridad ────────────────────────────────────────

    @Test
    void incidentesPorPrioridadFiltraPorEstadoAunqueVengaEnMinusculasOConTilde() {
        List<IncidenteService.IncidenteParaMetricas> lista = new ArrayList<>();
        lista.addAll(repetir(4, incidente("2026-12-01T15:00:00", PrioridadIncidente.ALTA, EstadoIncidente.FINALIZADO)));
        lista.addAll(repetir(6, incidente("2026-12-01T15:00:00", PrioridadIncidente.MEDIA, EstadoIncidente.CANCELADO)));
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(lista);

        CatalogoMetricasIa.ResultadoMetrica resultado = catalogo.consultar(consulta("incidentes_por_prioridad", null,
                Map.of("estado", "finalizado"), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1)), null, null);

        assertEquals(List.of(List.of("Alta", 4L)), resultado.getTabla().getFilas());
        assertEquals(Map.of("estado", "FINALIZADO"), resultado.getConsulta().getFiltros());
        assertEquals("Incidentes por prioridad", resultado.getConsulta().getNombre());
        assertEquals(List.of("prioridad"), resultado.getConsulta().getAgruparPor());
    }

    // ─── incidentes_por_estado ───────────────────────────────────────────

    @Test
    void incidentesPorEstadoSigueElOrdenDelCircuitoYUsaEtiquetasEnEspanol() {
        List<IncidenteService.IncidenteParaMetricas> lista = new ArrayList<>();
        lista.addAll(repetir(3, incidente("2026-12-01T15:00:00", PrioridadIncidente.ALTA, EstadoIncidente.CANCELADO)));
        lista.addAll(repetir(7, incidente("2026-12-01T15:00:00", PrioridadIncidente.ALTA, EstadoIncidente.EN_PROCESO)));
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(lista);

        SeccionInformeDTO tabla = tabla(consulta("incidentes_por_estado", null, Map.of("prioridad", "Alta"),
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1)));

        assertEquals(List.of(List.of("En proceso", 7L), List.of("Cancelado", 3L)), tabla.getFilas());
    }

    // ─── flota_por_estado ────────────────────────────────────────────────

    @Test
    void flotaPorEstadoEsElEstadoActualYNoUsaPeriodo() {
        List<Movil> flota = new ArrayList<>();
        for (int i = 0; i < 6; i++) flota.add(movil("M-0" + i, EstadoMovil.OPERATIVO, TipoMovil.AMBULANCIA_UTIM, "Base Norte"));
        for (int i = 0; i < 2; i++) flota.add(movil("M-1" + i, EstadoMovil.EN_SERVICIO, TipoMovil.AMBULANCIA_TRASLADO, "Base Sur"));
        for (int i = 0; i < 3; i++) flota.add(movil("M-2" + i, EstadoMovil.EN_MANTENIMIENTO, TipoMovil.AMBULANCIA_UTIM, "Base Sur"));
        when(movilService.listarTodos()).thenReturn(flota);

        CatalogoMetricasIa.ResultadoMetrica resultado = catalogo.consultar(
                consulta("flota_por_estado", null, null, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31)), null, null);

        assertEquals(List.of(
                List.of("Operativo", 6L),
                List.of("En servicio", 2L),
                List.of("En traslado", 0L),
                List.of("En mantenimiento", 3L),
                List.of("Fuera de servicio", 0L)), resultado.getTabla().getFilas());
        assertEquals(List.of("Total", 11L), resultado.getTabla().getTotales());
        assertNull(resultado.getConsulta().getDesde());
        assertNull(resultado.getConsulta().getHasta());
        verifyNoInteractions(incidenteService);
    }

    // ─── equipos_medicos_por_estado ──────────────────────────────────────

    @Test
    void equiposMedicosPorEstadoYTipoSoloCuentaAgregados() {
        List<TableroService.EquipoParaMetricas> equipos = new ArrayList<>();
        for (int i = 0; i < 4; i++) equipos.add(new TableroService.EquipoParaMetricas("RESPIRADOR", "OPERATIVO"));
        equipos.add(new TableroService.EquipoParaMetricas("RESPIRADOR", "AVERIADO"));
        for (int i = 0; i < 3; i++) equipos.add(new TableroService.EquipoParaMetricas("ELECTROCARDIOGRAFO", "DISPONIBLE"));
        when(tableroService.listarEquiposParaMetricas()).thenReturn(equipos);

        SeccionInformeDTO tabla = tabla(consulta("equipos_medicos_por_estado", List.of("tipo_equipo", "estado"), null, null, null));

        assertEquals(List.of("Tipo de equipo", "Operativo (en un móvil)", "Disponible", "Averiado", "Total"), tabla.getColumnas());
        assertEquals(List.of(
                List.of("Electrocardiógrafo", 0L, 3L, 0L, 3L),
                List.of("Respirador", 4L, 0L, 1L, 5L)), tabla.getFilas());
        assertEquals(List.of("Total", 4L, 3L, 1L, 8L), tabla.getTotales());
    }

    // ─── insumos_por_situacion_stock ─────────────────────────────────────

    @Test
    void insumosPorSituacionDeStockEsElEstadoActualYSeFiltraPorCategoria() {
        List<TableroService.StockParaMetricas> stock = new ArrayList<>();
        stock.add(new TableroService.StockParaMetricas("MEDICACION", "SIN_STOCK"));
        for (int i = 0; i < 3; i++) stock.add(new TableroService.StockParaMetricas("MEDICACION", "BAJO_MINIMO"));
        for (int i = 0; i < 5; i++) stock.add(new TableroService.StockParaMetricas("DESCARTABLE", "SUFICIENTE"));
        for (int i = 0; i < 4; i++) stock.add(new TableroService.StockParaMetricas("MEDICACION", "SUFICIENTE"));
        when(tableroService.listarStockParaMetricas()).thenReturn(stock);

        CatalogoMetricasIa.ResultadoMetrica resultado = catalogo.consultar(
                consulta("insumos_por_situacion_stock", null, null, LocalDate.of(2026, 1, 1), null), null, null);

        assertNull(resultado.getConsulta().getDesde());
        assertEquals(List.of("Situación de stock", "Cantidad"), resultado.getTabla().getColumnas());
        assertEquals(List.of(
                List.of("Sin stock", 1L),
                List.of("Bajo mínimo", 3L),
                List.of("Stock suficiente", 9L)), resultado.getTabla().getFilas());

        SeccionInformeDTO medicacion = tabla(consulta("insumos_por_situacion_stock", List.of("situacion_stock"),
                Map.of("categoria", "medicación"), null, null));
        assertEquals(List.of("Total", 8L), medicacion.getTotales());
    }

    // ─── consumo_por_categoria ───────────────────────────────────────────

    @Test
    void consumoPorCategoriaSumaUnidadesDelPeriodoYSeDesglosaPorMes() {
        when(tableroService.listarConsumosParaMetricas(any(), any())).thenReturn(List.of(
                new TableroService.ConsumoParaMetricas(LocalDateTime.parse("2026-11-10T15:00"), "MEDICACION", 6),
                new TableroService.ConsumoParaMetricas(LocalDateTime.parse("2026-12-02T15:00"), "MEDICACION", 4),
                new TableroService.ConsumoParaMetricas(LocalDateTime.parse("2026-12-03T15:00"), "CURACION", 10)));

        SeccionInformeDTO tabla = tabla(consulta("consumo_por_categoria", List.of("categoria", "mes"), null,
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 17)));

        assertEquals(List.of("Categoría", "11/2026", "12/2026", "Total"), tabla.getColumnas());
        assertEquals(List.of(
                List.of("Medicación", 6L, 4L, 10L),
                List.of("Curación", 0L, 10L, 10L)), tabla.getFilas());
        assertEquals(List.of("Total", 6L, 14L, 20L), tabla.getTotales());
        verify(tableroService).listarConsumosParaMetricas(
                LocalDateTime.parse("2026-11-01T03:00"), LocalDateTime.parse("2026-12-18T03:00"));

        SeccionInformeDTO simple = tabla(consulta("consumo_por_categoria", null, Map.of("categoria", "CURACION"),
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 17)));
        assertEquals(List.of("Categoría", "Unidades"), simple.getColumnas());
        assertEquals(List.of("Total", 10L), simple.getTotales());
    }

    // ─── reposiciones_por_estado ─────────────────────────────────────────

    @Test
    void reposicionesPorEstadoSeparaPedidosDeMovilesYSolicitudesInternas() {
        List<TableroService.ReposicionParaMetricas> pedidos = new ArrayList<>();
        for (int i = 0; i < 4; i++) pedidos.add(new TableroService.ReposicionParaMetricas(LocalDateTime.parse("2026-12-10T15:00"), "COMPLETADA", false));
        for (int i = 0; i < 3; i++) pedidos.add(new TableroService.ReposicionParaMetricas(LocalDateTime.parse("2026-12-11T15:00"), "PENDIENTE", true));
        pedidos.add(new TableroService.ReposicionParaMetricas(LocalDateTime.parse("2026-12-12T15:00"), "PENDIENTE", false));
        when(tableroService.listarReposicionesParaMetricas(any(), any())).thenReturn(pedidos);

        SeccionInformeDTO tabla = tabla(consulta("reposiciones_por_estado", List.of("estado", "tipo_solicitud"), null,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17)));

        assertEquals(List.of("Estado", "Pedido de móvil", "Solicitud interna", "Total"), tabla.getColumnas());
        assertEquals(List.of(
                List.of("Pendiente", 1L, 3L, 4L),
                List.of("Completada", 4L, 0L, 4L)), tabla.getFilas());

        SeccionInformeDTO internas = tabla(consulta("reposiciones_por_estado", null, Map.of("tipo_solicitud", "interna"),
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17)));
        assertEquals(List.of("Total", 3L), internas.getTotales());
    }

    // ─── Bug 2026-12-20: ninguna métrica oculta grupos chicos ───────────

    @Test
    void unPeriodoConDosIncidentesMuestraLasCifrasYElTotalExactos() {
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(List.of(
                incidente("2026-12-02T15:00:00", PrioridadIncidente.ALTA, EstadoIncidente.FINALIZADO),
                incidente("2026-12-02T16:00:00", PrioridadIncidente.BAJA, EstadoIncidente.FINALIZADO)));

        SeccionInformeDTO tabla = tabla(consulta("incidentes_por_prioridad", null, null,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3)));

        assertTrue(tabla.getFilas().contains(List.of("Alta", 1L)));
        assertTrue(tabla.getFilas().contains(List.of("Baja", 1L)));
        assertEquals(List.of("Total", 2L), tabla.getTotales());
    }

    // ─── incidentes_por_movil ────────────────────────────────────────────

    @Test
    void incidentesPorMovilRankeaLosDiezConMasIncidentesYSumaElRestoEnOtros() {
        List<IncidenteService.IncidenteParaMetricas> incidentes = new ArrayList<>();
        for (int m = 1; m <= 12; m++) incidentes.addAll(repetir(m + 2, enMovil(String.format("M-%03d", m))));
        incidentes.add(enMovil(null));
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(incidentes);

        SeccionInformeDTO tabla = tabla(consulta("incidentes_por_movil", null, null,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17)));

        assertEquals(List.of("Móvil", "Cantidad"), tabla.getColumnas());
        assertEquals(11, tabla.getFilas().size());
        assertEquals(List.of("M-012", 14L), tabla.getFilas().get(0));
        assertEquals(List.of("M-003", 5L), tabla.getFilas().get(9));
        // M-001 (3) y M-002 (4) van juntos; el incidente sin móvil no se cuenta
        assertEquals(List.of("Otros (2)", 7L), tabla.getFilas().get(10));
        assertEquals(List.of("Total", 102L), tabla.getTotales());
    }

    @Test
    void incidentesPorMovilNoMuestraLosIncidentesSinMovil() {
        // Los cancelados antes de asignar un móvil no tienen móvil: no son incidentes atendidos por ninguno.
        List<IncidenteService.IncidenteParaMetricas> incidentes = new ArrayList<>(repetir(4, enMovil("M-101")));
        incidentes.addAll(repetir(19, enMovil(null)));
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(incidentes);

        SeccionInformeDTO tabla = tabla(consulta("incidentes_por_movil", List.of("movil", "estado"), null,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17)));

        assertEquals(1, tabla.getFilas().size());
        assertEquals("M-101", tabla.getFilas().get(0).get(0));
        assertEquals(4L, tabla.getTotales().get(tabla.getTotales().size() - 1));
        assertFalse(tabla.toString().contains("Sin móvil"), tabla.toString());
    }

    @Test
    void incidentesPorMovilMuestraLosGruposChicosConSuCifraExacta() {
        List<IncidenteService.IncidenteParaMetricas> incidentes = new ArrayList<>(repetir(5, enMovil("M-101")));
        incidentes.add(enMovil("M-102"));
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(incidentes);

        SeccionInformeDTO tabla = tabla(consulta("incidentes_por_movil", null, null,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17)));

        assertEquals(List.of(List.of("M-101", 5L), List.of("M-102", 1L)), tabla.getFilas());
        assertEquals(List.of("Total", 6L), tabla.getTotales());
    }

    // ─── consumo_por_insumo ──────────────────────────────────────────────

    @Test
    void consumoPorInsumoOrdenaDeMayorAMenorConUnidadesExactasYFiltraPorCategoria() {
        LocalDateTime fecha = LocalDateTime.parse("2026-12-10T15:00");
        when(tableroService.listarConsumosParaMetricas(any(), any())).thenReturn(List.of(
                new TableroService.ConsumoParaMetricas(fecha, "DESCARTABLE", "Guantes", 40),
                new TableroService.ConsumoParaMetricas(fecha, "DESCARTABLE", "Gasas", 15),
                new TableroService.ConsumoParaMetricas(fecha, "DESCARTABLE", "Guantes", 20),
                new TableroService.ConsumoParaMetricas(fecha, "MEDICACION", "Adrenalina", 1)));

        SeccionInformeDTO tabla = tabla(consulta("consumo_por_insumo", null, null,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17)));

        assertEquals(List.of("Insumo", "Unidades"), tabla.getColumnas());
        assertEquals(List.of(List.of("Guantes", 60L), List.of("Gasas", 15L), List.of("Adrenalina", 1L)), tabla.getFilas());
        assertEquals(List.of("Total", 76L), tabla.getTotales());

        SeccionInformeDTO medicacion = tabla(consulta("consumo_por_insumo", null, Map.of("categoria", "Medicación"),
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17)));
        assertEquals(List.of(List.of("Adrenalina", 1L)), medicacion.getFilas());
    }

    // ─── horas_guardia_por_persona (decisión 2026-12-19: datos del personal sí, de pacientes no) ─

    @Test
    void horasDeGuardiaPorPersonaRankeaConNombreYHorasExactas() {
        LocalDateTime inicio = LocalDateTime.parse("2026-12-10T10:00");
        when(tableroService.listarGuardiasParaMetricas(any(), any())).thenReturn(List.of(
                new TableroService.GuardiaParaMetricas(inicio, "sperez", "Sofía Pérez", "ENF", "MOVIL", 12),
                new TableroService.GuardiaParaMetricas(inicio, "sperez", "Sofía Pérez", "ENF", "CENTRAL", 24),
                new TableroService.GuardiaParaMetricas(inicio, "dfernandez", "Diego Fernández", "JEF", "MOVIL", 1)));

        SeccionInformeDTO tabla = tabla(consulta("horas_guardia_por_persona", null, null,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17)));

        assertEquals(List.of("Persona", "Horas"), tabla.getColumnas());
        assertEquals(List.of(List.of("Sofía Pérez", 36L), List.of("Diego Fernández", 1L)), tabla.getFilas());
        assertEquals(List.of("Total", 37L), tabla.getTotales());

        SeccionInformeDTO central = tabla(consulta("horas_guardia_por_persona", List.of("persona", "tipo_guardia"),
                Map.of("tipo_guardia", "central"), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17)));
        assertEquals(List.of(List.of("Sofía Pérez", 24L, 24L)), central.getFilas());

        // El rol responde "qué enfermero hizo más horas": como filtro y como desglose.
        SeccionInformeDTO enfermeria = tabla(consulta("horas_guardia_por_persona", null,
                Map.of("rol", "ENF"), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17)));
        assertEquals(List.of(List.of("Sofía Pérez", 36L)), enfermeria.getFilas());
        SeccionInformeDTO porRol = tabla(consulta("horas_guardia_por_persona", List.of("persona", "rol"), null,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17)));
        assertTrue(porRol.getColumnas().containsAll(List.of("Persona", "Enfermería", "Jefatura de enfermería")),
                porRol.getColumnas().toString());
        assertEquals(List.of("Total", 36L, 1L, 37L), porRol.getTotales());
    }

    // ─── Rankings: los que quedaron en cero, orden de menor a mayor y cantidad de filas ─

    private static ConsultaMetricaDTO ranking(String metrica, Map<String, String> filtros, String orden, Integer limite) {
        ConsultaMetricaDTO dto = consulta(metrica, null, filtros, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17));
        dto.setOrden(orden);
        dto.setLimite(limite);
        return dto;
    }

    @Test
    void consumoPorInsumoIncluyeLosInsumosSinConsumoYOrdenaDeMenorAMayor() {
        LocalDateTime fecha = LocalDateTime.parse("2026-12-10T15:00");
        when(tableroService.listarConsumosParaMetricas(any(), any())).thenReturn(List.of(
                new TableroService.ConsumoParaMetricas(fecha, "CURACION", "Guantes L", 5)));
        when(tableroService.listarInsumosParaMetricas()).thenReturn(List.of(
                new TableroService.InsumoParaMetricas("Guantes L", "CURACION"),
                new TableroService.InsumoParaMetricas("Gasas", "CURACION"),
                new TableroService.InsumoParaMetricas("Adrenalina", "MEDICACION")));

        SeccionInformeDTO menor = tabla(ranking("consumo_por_insumo", null, "menor", null));
        assertEquals(List.of(List.of("Adrenalina", 0L), List.of("Gasas", 0L), List.of("Guantes L", 5L)), menor.getFilas());
        assertEquals(List.of("Total", 5L), menor.getTotales());

        SeccionInformeDTO curacion = tabla(ranking("consumo_por_insumo", Map.of("categoria", "CURACION"), "menor", null));
        assertEquals(List.of(List.of("Gasas", 0L), List.of("Guantes L", 5L)), curacion.getFilas());
    }

    @Test
    void horasDeGuardiaIncluyeAQuienNoHizoGuardiasYRespetaElFiltroDeRol() {
        when(tableroService.listarGuardiasParaMetricas(any(), any())).thenReturn(List.of(
                new TableroService.GuardiaParaMetricas(LocalDateTime.parse("2026-12-10T10:00"), "sperez", "Sofía Pérez", "ENF", "MOVIL", 12)));
        when(tableroService.listarPersonalParaMetricas()).thenReturn(List.of(
                new TableroService.PersonaParaMetricas("sperez", "Sofía Pérez", "ENF"),
                new TableroService.PersonaParaMetricas("aruiz", "Ana Ruiz", "ENF"),
                new TableroService.PersonaParaMetricas("jgomez", "Juan Gómez", "JEF")));

        SeccionInformeDTO tabla = tabla(ranking("horas_guardia_por_persona", Map.of("rol", "ENF"), "menor", null));

        assertEquals(List.of(List.of("Ana Ruiz", 0L), List.of("Sofía Pérez", 12L)), tabla.getFilas());
        assertEquals(List.of("Total", 12L), tabla.getTotales());
    }

    @Test
    void incidentesPorMovilIncluyeLosMovilesSinIncidentes() {
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(new ArrayList<>(repetir(4, enMovil("M-01"))));
        Movil m1 = new Movil();
        m1.setNumeroInterno("M-01");
        Movil m2 = new Movil();
        m2.setNumeroInterno("M-02");
        when(movilService.listarTodos()).thenReturn(List.of(m1, m2));

        SeccionInformeDTO tabla = tabla(ranking("incidentes_por_movil", null, null, null));

        assertEquals(List.of(List.of("M-01", 4L), List.of("M-02", 0L)), tabla.getFilas());
    }

    @Test
    void elLimiteDecideCuantasFilasSeVenAntesDeOtrosYSeValidaElOrden() {
        LocalDateTime fecha = LocalDateTime.parse("2026-12-10T15:00");
        List<TableroService.ConsumoParaMetricas> consumos = new ArrayList<>();
        for (int i = 1; i <= 5; i++) consumos.add(new TableroService.ConsumoParaMetricas(fecha, "CURACION", "Insumo " + i, i));
        when(tableroService.listarConsumosParaMetricas(any(), any())).thenReturn(consumos);

        SeccionInformeDTO tabla = tabla(ranking("consumo_por_insumo", null, "mayor", 3));
        assertEquals(List.of(List.of("Insumo 5", 5L), List.of("Insumo 4", 4L), List.of("Insumo 3", 3L),
                List.of("Otros (2)", 3L)), tabla.getFilas());

        assertThrows(IllegalArgumentException.class, () -> tabla(ranking("consumo_por_insumo", null, "al revés", null)));
        assertThrows(IllegalArgumentException.class, () -> tabla(ranking("consumo_por_insumo", null, null, 0)));
        assertThrows(IllegalArgumentException.class, () -> tabla(ranking("flota_por_estado", null, "menor", null)));
    }

    // ─── Etapa 1: dimensiones nuevas y métricas de conteo ─────────────────

    private static Movil movil(String numero, EstadoMovil estado, TipoMovil tipo, String base) {
        Movil m = new Movil();
        m.setNumeroInterno(numero);
        m.setEstadoMovil(estado);
        m.setTipoMovil(tipo);
        m.setBaseOperativa(base);
        return m;
    }

    private SeccionInformeDTO tablaDiciembre(String metrica, List<String> agruparPor, Map<String, String> filtros) {
        return tabla(consulta(metrica, agruparPor, filtros, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17)));
    }

    @Test
    void incidentesPorDiaDeLaSemanaYFranjaHorariaEnHoraArgentina() {
        // 13:00 UTC del lunes 14/12 = 10:00 en Argentina; 02:00 UTC del miércoles 16/12 = 23:00 del martes 15/12
        List<IncidenteService.IncidenteParaMetricas> incidentes = new ArrayList<>();
        for (int i = 0; i < 3; i++) incidentes.add(new IncidenteService.IncidenteParaMetricas(
                LocalDateTime.parse("2026-12-14T13:00"), PrioridadIncidente.ALTA, EstadoIncidente.FINALIZADO));
        for (int i = 0; i < 4; i++) incidentes.add(new IncidenteService.IncidenteParaMetricas(
                LocalDateTime.parse("2026-12-16T02:00"), PrioridadIncidente.BAJA, EstadoIncidente.FINALIZADO));
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(incidentes);

        assertEquals(List.of(List.of("Lunes", 3L), List.of("Martes", 4L)),
                tablaDiciembre("incidentes_por_periodo", List.of("dia_semana"), null).getFilas());
        assertEquals(List.of(List.of("Mañana (6 a 12 h)", 3L), List.of("Noche (18 a 24 h)", 4L)),
                tablaDiciembre("incidentes_por_periodo", List.of("franja_horaria"), null).getFilas());
        assertEquals(List.of(List.of("10 h", 3L), List.of("23 h", 4L)),
                tablaDiciembre("incidentes_por_periodo", List.of("hora"), null).getFilas());
    }

    @Test
    void incidentesPorEstadoSeparaLosCanceladosSinMovil() {
        LocalDateTime fecha = LocalDateTime.parse("2026-12-10T15:00");
        List<IncidenteService.IncidenteParaMetricas> incidentes = new ArrayList<>();
        for (int i = 0; i < 5; i++) incidentes.add(new IncidenteService.IncidenteParaMetricas(fecha, PrioridadIncidente.ALTA, EstadoIncidente.CANCELADO, null, null));
        for (int i = 0; i < 4; i++) incidentes.add(new IncidenteService.IncidenteParaMetricas(fecha, PrioridadIncidente.ALTA, EstadoIncidente.CANCELADO, "M-01", "Base Norte"));
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(incidentes);

        SeccionInformeDTO tabla = tablaDiciembre("incidentes_por_estado", List.of("estado", "asignacion"), Map.of("estado", "CANCELADO"));

        assertEquals(List.of("Estado", "Con móvil asignado", "Sin móvil asignado", "Total"), tabla.getColumnas());
        assertEquals(List.of(List.of("Cancelado", 4L, 5L, 9L)), tabla.getFilas());
    }

    @Test
    void incidentesPorBaseOperativa() {
        LocalDateTime fecha = LocalDateTime.parse("2026-12-10T15:00");
        List<IncidenteService.IncidenteParaMetricas> incidentes = new ArrayList<>();
        for (int i = 0; i < 3; i++) incidentes.add(new IncidenteService.IncidenteParaMetricas(fecha, PrioridadIncidente.ALTA, EstadoIncidente.FINALIZADO, "M-01", "Base Norte"));
        for (int i = 0; i < 6; i++) incidentes.add(new IncidenteService.IncidenteParaMetricas(fecha, PrioridadIncidente.ALTA, EstadoIncidente.FINALIZADO, "M-02", "Base Sur"));
        incidentes.add(new IncidenteService.IncidenteParaMetricas(fecha, PrioridadIncidente.ALTA, EstadoIncidente.CANCELADO, null, null));
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(incidentes);

        SeccionInformeDTO tabla = tablaDiciembre("incidentes_por_movil", List.of("base"), null);

        assertEquals(List.of(List.of("Base Norte", 3L), List.of("Base Sur", 6L)), tabla.getFilas());
        assertEquals(List.of("Total", 9L), tabla.getTotales());
    }

    @Test
    void flotaPorTipoDeMovilYBase() {
        when(movilService.listarTodos()).thenReturn(List.of(
                movil("M-01", EstadoMovil.OPERATIVO, TipoMovil.AMBULANCIA_UTIM, "Base Norte"),
                movil("M-02", EstadoMovil.FUERA_DE_SERVICIO, TipoMovil.AMBULANCIA_UTIM, "Base Sur"),
                movil("M-03", EstadoMovil.OPERATIVO, TipoMovil.VEHICULO_APOYO, "Base Sur")));

        SeccionInformeDTO porTipo = tablaDiciembre("flota_por_estado", List.of("tipo_movil", "estado"), null);
        assertEquals(List.of("Tipo de móvil", "Operativo", "Fuera de servicio", "Total"), porTipo.getColumnas());
        assertEquals(List.of(List.of("Ambulancia UTIM", 1L, 1L, 2L), List.of("Vehículo de apoyo", 1L, 0L, 1L)), porTipo.getFilas());

        SeccionInformeDTO porBase = tablaDiciembre("flota_por_estado", List.of("base"), null);
        assertEquals(List.of(List.of("Base Norte", 1L), List.of("Base Sur", 2L)), porBase.getFilas());
    }

    @Test
    void consumoPorMovilIncluyeLosMovilesSinConsumo() {
        LocalDateTime fecha = LocalDateTime.parse("2026-12-10T15:00");
        when(tableroService.listarConsumosParaMetricas(any(), any())).thenReturn(List.of(
                new TableroService.ConsumoParaMetricas(fecha, "CURACION", "Gasas", 7, "M-01"),
                new TableroService.ConsumoParaMetricas(fecha, "MEDICACION", "Adrenalina", 2, "M-01")));
        when(movilService.listarTodos()).thenReturn(List.of(
                movil("M-01", EstadoMovil.OPERATIVO, TipoMovil.AMBULANCIA_UTIM, null),
                movil("M-02", EstadoMovil.OPERATIVO, TipoMovil.AMBULANCIA_UTIM, null)));

        SeccionInformeDTO tabla = tablaDiciembre("consumo_por_movil", null, null);

        assertEquals(List.of("Móvil", "Unidades"), tabla.getColumnas());
        assertEquals(List.of(List.of("M-01", 9L), List.of("M-02", 0L)), tabla.getFilas());
    }

    @Test
    void reposicionesPorMovilYPrioridad() {
        LocalDateTime fecha = LocalDateTime.parse("2026-12-10T15:00");
        when(tableroService.listarReposicionesParaMetricas(any(), any())).thenReturn(List.of(
                new TableroService.ReposicionParaMetricas(fecha, "PENDIENTE", false, "M-01", "URGENTE"),
                new TableroService.ReposicionParaMetricas(fecha, "COMPLETADA", false, "M-01", "NORMAL"),
                new TableroService.ReposicionParaMetricas(fecha, "COMPLETADA", false, "M-02", "URGENTE")));

        SeccionInformeDTO tabla = tablaDiciembre("reposiciones_por_estado", List.of("movil", "prioridad"), null);

        assertEquals(List.of("Móvil", "Urgente", "Normal", "Total"), tabla.getColumnas());
        assertEquals(List.of(List.of("M-01", 1L, 1L, 2L), List.of("M-02", 1L, 0L, 1L)), tabla.getFilas());
        assertEquals(List.of("Total", 2L, 1L, 3L), tabla.getTotales());
    }

    @Test
    void agrupadoPorMovilElTotalNoSumaLasSolicitudesInternas() {
        LocalDateTime fecha = LocalDateTime.parse("2026-12-10T15:00");
        when(tableroService.listarReposicionesParaMetricas(any(), any())).thenReturn(List.of(
                new TableroService.ReposicionParaMetricas(fecha, "PENDIENTE", false, "M-01", "URGENTE"),
                new TableroService.ReposicionParaMetricas(fecha, "PENDIENTE", true, null, "NORMAL"),
                new TableroService.ReposicionParaMetricas(fecha, "PENDIENTE", true, null, "NORMAL")));

        SeccionInformeDTO tabla = tablaDiciembre("reposiciones_por_estado", List.of("movil"), null);

        assertEquals(List.of(List.of("M-01", 1L)), tabla.getFilas());
        assertEquals(List.of("Total", 1L), tabla.getTotales());
    }

    @Test
    void horasDeGuardiaPorTurno() {
        LocalDateTime inicio = LocalDateTime.parse("2026-12-10T10:00");
        when(tableroService.listarGuardiasParaMetricas(any(), any())).thenReturn(List.of(
                new TableroService.GuardiaParaMetricas(inicio, "sperez", "Sofía Pérez", "ENF", "MOVIL", 12, "7-19"),
                new TableroService.GuardiaParaMetricas(inicio, "sperez", "Sofía Pérez", "ENF", "MOVIL", 24, "7-7")));

        SeccionInformeDTO tabla = tablaDiciembre("horas_guardia_por_persona", List.of("persona", "turno"), null);

        assertEquals(List.of("Persona", "Turno 7:00 - 19:00", "Turno 7:00 - 7:00 (guardia completa)", "Total"), tabla.getColumnas());
        assertEquals(List.of(List.of("Sofía Pérez", 12L, 24L, 36L)), tabla.getFilas());
    }

    @Test
    void guardiasPorCierreDistingueAutomaticasExcedidasYEnCurso() {
        LocalDateTime inicio = LocalDateTime.parse("2026-12-10T10:00");
        when(datos.listarCierresDeGuardia(any(), any())).thenReturn(List.of(
                new DatosMetricasIaService.CierreGuardiaParaMetricas(inicio, "FINALIZADA", false, false, "MOVIL", "7-19", "ENF"),
                new DatosMetricasIaService.CierreGuardiaParaMetricas(inicio, "FINALIZADA", true, false, "MOVIL", "7-19", "ENF"),
                new DatosMetricasIaService.CierreGuardiaParaMetricas(inicio, "FINALIZADA", true, true, "MOVIL", "7-19", "ENF"),
                new DatosMetricasIaService.CierreGuardiaParaMetricas(inicio, "ACTIVA", false, false, "CENTRAL", "7-7", "JEF")));

        // El sistema marca la guardia como excedida y después la cierra solo: cuenta en las dos dimensiones.
        assertEquals(List.of(List.of("Cerrada por el personal", 2L), List.of("Cerrada automáticamente", 1L), List.of("En curso", 1L)),
                tablaDiciembre("guardias_por_cierre", null, null).getFilas());
        assertEquals(List.of(List.of("Dentro del turno", 2L), List.of("Excedió el turno", 2L)),
                tablaDiciembre("guardias_por_cierre", List.of("excedida"), null).getFilas());
        // Sin rol: en un rol de una o dos personas mostraría el desempeño de alguien en particular.
        assertThrows(IllegalArgumentException.class, () -> tablaDiciembre("guardias_por_cierre", null, Map.of("rol", "JEF")));
        assertThrows(IllegalArgumentException.class, () -> tablaDiciembre("guardias_por_cierre", List.of("cierre", "rol"), null));
    }

    @Test
    void stockPorInsumoMuestraElMinimoYSeOrdenaDeMenorAMayor() {
        when(datos.listarStockPorInsumo()).thenReturn(List.of(
                new DatosMetricasIaService.StockInsumoParaMetricas("Gasas", "CURACION", 40, 20),
                new DatosMetricasIaService.StockInsumoParaMetricas("Adrenalina", "MEDICACION", 2, 10),
                new DatosMetricasIaService.StockInsumoParaMetricas("Guantes L", "DESCARTABLE", 0, 50)));
        ConsultaMetricaDTO menor = consulta("stock_por_insumo", null, null, null, null);
        menor.setOrden("menor");

        SeccionInformeDTO tabla = tabla(menor);

        assertEquals(List.of("Insumo", "Unidades en stock"), tabla.getColumnas());
        assertEquals(List.of(List.of("Guantes L (mínimo 50)", 0L), List.of("Adrenalina (mínimo 10)", 2L),
                List.of("Gasas (mínimo 20)", 40L)), tabla.getFilas());
        SeccionInformeDTO bajos = tabla(consulta("stock_por_insumo", null, Map.of("situacion_stock", "BAJO_MINIMO"), null, null));
        assertEquals(List.of(List.of("Adrenalina (mínimo 10)", 2L)), bajos.getFilas());
    }

    @Test
    void movimientosDelDepositoSumanUnidadesPorTipo() {
        LocalDateTime fecha = LocalDateTime.parse("2026-12-10T15:00");
        when(datos.listarMovimientosDeposito(any(), any())).thenReturn(List.of(
                new DatosMetricasIaService.MovimientoDepositoParaMetricas(fecha, "INGRESO", "CURACION", "Gasas", 100),
                new DatosMetricasIaService.MovimientoDepositoParaMetricas(fecha, "ENTREGA_REPOSICION", "CURACION", "Gasas", -30),
                new DatosMetricasIaService.MovimientoDepositoParaMetricas(fecha, "AJUSTE_NEGATIVO", "CURACION", "Gasas", -5),
                new DatosMetricasIaService.MovimientoDepositoParaMetricas(fecha, "CAMBIO_MINIMO", "CURACION", "Gasas", 0)));

        SeccionInformeDTO tabla = tablaDiciembre("movimientos_deposito", null, null);

        assertEquals(List.of(List.of("Ingreso", 100L), List.of("Ajuste negativo", 5L), List.of("Entrega por reposición", 30L)),
                tabla.getFilas());
    }

    @Test
    void asignacionesPorTipoMuestraLosGruposChicosExactos() {
        LocalDateTime fecha = LocalDateTime.parse("2026-12-10T15:00");
        List<DatosMetricasIaService.AsignacionParaMetricas> eventos = new ArrayList<>();
        for (int i = 0; i < 5; i++) eventos.add(new DatosMetricasIaService.AsignacionParaMetricas(fecha, "ASIGNACION_INICIAL", "M-01"));
        eventos.add(new DatosMetricasIaService.AsignacionParaMetricas(fecha, "RECHAZO", "M-01"));
        when(datos.listarAsignaciones(any(), any())).thenReturn(eventos);

        SeccionInformeDTO tabla = tablaDiciembre("asignaciones_por_tipo", null, null);

        assertEquals(List.of(List.of("Asignación inicial", 5L), List.of("Rechazo", 1L)), tabla.getFilas());
    }

    @Test
    void controlesPorResultadoYFaltantesPorMovil() {
        LocalDateTime fecha = LocalDateTime.parse("2026-12-10T15:00");
        when(datos.listarControles(any(), any())).thenReturn(List.of(
                new DatosMetricasIaService.ControlParaMetricas(fecha, "CONFORME", "M-01", 0),
                new DatosMetricasIaService.ControlParaMetricas(fecha, "CON_NOVEDADES", "M-01", 4),
                new DatosMetricasIaService.ControlParaMetricas(fecha, "CON_NOVEDADES", "M-02", 7)));

        assertEquals(List.of(List.of("Conforme", 1L), List.of("Con novedades", 2L)),
                tablaDiciembre("controles_por_resultado", null, null).getFilas());
        SeccionInformeDTO faltantes = tablaDiciembre("faltantes_en_controles", null, null);
        assertEquals(List.of("Móvil", "Faltantes"), faltantes.getColumnas());
        assertEquals(List.of(List.of("M-02", 7L), List.of("M-01", 4L)), faltantes.getFilas());
    }

    @Test
    void mantenimientosPorTipoYEquipo() {
        when(datos.listarMantenimientos(any(), any())).thenReturn(List.of(
                new DatosMetricasIaService.MantenimientoParaMetricas(LocalDate.of(2026, 12, 3), "PREVENTIVO", "RESPIRADOR"),
                new DatosMetricasIaService.MantenimientoParaMetricas(LocalDate.of(2026, 12, 4), "CORRECTIVO", "RESPIRADOR"),
                new DatosMetricasIaService.MantenimientoParaMetricas(LocalDate.of(2026, 12, 5), "PREVENTIVO", "CARDIODESFIBRILADOR")));

        SeccionInformeDTO tabla = tablaDiciembre("mantenimientos_por_tipo", List.of("tipo_mantenimiento", "tipo_equipo"), null);

        assertEquals(List.of("Tipo de mantenimiento", "Cardiodesfibrilador", "Respirador", "Total"), tabla.getColumnas());
        assertEquals(List.of(List.of("Preventivo", 1L, 1L, 2L), List.of("Correctivo", 0L, 1L, 1L)), tabla.getFilas());
    }

    // ─── Etapa 2: tiempos ────────────────────────────────────────────────

    private static DatosMetricasIaService.TiempoIncidenteParaMetricas incidente(String prioridad, String estado,
                                                                               Integer minutosLlegada, Integer minutosCierre) {
        LocalDateTime asignacion = LocalDateTime.parse("2026-12-10T15:00");
        return new DatosMetricasIaService.TiempoIncidenteParaMetricas(asignacion,
                minutosLlegada == null ? null : asignacion.plusMinutes(minutosLlegada),
                minutosCierre == null ? null : asignacion.plusMinutes(minutosCierre),
                prioridad, estado, "M-01", "Base Norte");
    }

    @Test
    void tiempoDeRespuestaDaPromedioMedianaYCasosAunqueElGrupoSeaChico() {
        when(datos.listarTiemposIncidentes(any(), any())).thenReturn(List.of(
                incidente("ALTA", "FINALIZADO", 10, 60),
                incidente("ALTA", "FINALIZADO", 12, 70),
                incidente("ALTA", "FINALIZADO", 20, 90),
                incidente("BAJA", "FINALIZADO", 30, 100),
                incidente("BAJA", "FINALIZADO", 40, 110),
                incidente("MEDIA", "CANCELADO", null, 5)));

        SeccionInformeDTO tabla = tablaDiciembre("incidentes_tiempo_respuesta", List.of("prioridad"), null);

        assertEquals(List.of("Prioridad", "Promedio (minutos)", "Mediana (minutos)", "Casos"), tabla.getColumnas());
        // Alta: 3 casos, promedio 14, mediana 12. Baja: 2 casos, promedio y mediana 35.
        assertEquals(List.of(List.of("Alta", 14.0, 12.0, 3L),
                List.of("Baja", 35.0, 35.0, 2L)),
                tabla.getFilas());
        assertEquals(List.of("General", 22.4, 20.0, 5L), tabla.getTotales());
    }

    @Test
    void duracionDeLosIncidentesSoloCuentaLosFinalizados() {
        when(datos.listarTiemposIncidentes(any(), any())).thenReturn(List.of(
                incidente("ALTA", "FINALIZADO", 10, 60),
                incidente("ALTA", "FINALIZADO", 12, 90),
                incidente("ALTA", "FINALIZADO", 20, 121),
                incidente("ALTA", "CANCELADO", null, 5)));

        SeccionInformeDTO tabla = tablaDiciembre("incidentes_duracion", List.of("prioridad"), null);

        assertEquals(List.of(List.of("Alta", 90.3, 90.0, 3L)), tabla.getFilas());
    }

    @Test
    void tiempoDeAtencionDeLasReposicionesEnHorasSoloLasGestionadas() {
        LocalDateTime pedido = LocalDateTime.parse("2026-12-10T12:00");
        when(datos.listarGestionReposiciones(any(), any())).thenReturn(List.of(
                new DatosMetricasIaService.GestionReposicionParaMetricas(pedido, pedido.plusHours(2), "COMPLETADA", false, "M-01", "URGENTE"),
                new DatosMetricasIaService.GestionReposicionParaMetricas(pedido, pedido.plusHours(4), "PARCIAL", false, "M-02", "NORMAL"),
                new DatosMetricasIaService.GestionReposicionParaMetricas(pedido, pedido.plusMinutes(90), "COMPLETADA", true, null, "NORMAL"),
                new DatosMetricasIaService.GestionReposicionParaMetricas(pedido, null, "PENDIENTE", false, "M-01", "NORMAL")));

        SeccionInformeDTO tabla = tablaDiciembre("tiempo_atencion_reposiciones", List.of("estado"), null);

        // La solicitud interna no cuenta: al reabastecerla no se registra la hora de la gestión.
        assertEquals(List.of("Estado", "Promedio (horas)", "Mediana (horas)", "Casos"), tabla.getColumnas());
        assertEquals(List.of(List.of("Parcial", 4.0, 4.0, 1L), List.of("Completada", 2.0, 2.0, 1L)), tabla.getFilas());
        assertEquals(List.of("General", 3.0, 3.0, 2L), tabla.getTotales());
        assertThrows(IllegalArgumentException.class,
                () -> tablaDiciembre("tiempo_atencion_reposiciones", List.of("tipo_solicitud"), null));
    }

    @Test
    void cumplimientoDeLasReposicionesEsElPorcentajeEntregadoDeLoPedido() {
        LocalDateTime pedido = LocalDateTime.parse("2026-12-10T12:00");
        when(datos.listarItemsReposicion(any(), any())).thenReturn(List.of(
                new DatosMetricasIaService.ItemReposicionParaMetricas(pedido, "COMPLETADA", false, "M-01", "NORMAL", "CURACION", 10, 10),
                new DatosMetricasIaService.ItemReposicionParaMetricas(pedido, "PARCIAL", false, "M-01", "NORMAL", "MEDICACION", 10, 5),
                new DatosMetricasIaService.ItemReposicionParaMetricas(pedido, "RECHAZADA", true, null, "NORMAL", "MEDICACION", 5, 0),
                new DatosMetricasIaService.ItemReposicionParaMetricas(pedido, "PENDIENTE", false, "M-02", "NORMAL", "CURACION", 8, 0)));

        SeccionInformeDTO tabla = tablaDiciembre("cumplimiento_reposiciones", List.of("categoria"), null);

        assertEquals(List.of("Categoría", "Cumplimiento (%)", "Unidades pedidas", "Unidades entregadas"), tabla.getColumnas());
        assertEquals(List.of(List.of("Medicación", 33.3, 15L, 5L), List.of("Curación", 100.0, 10L, 10L)), tabla.getFilas());
        assertEquals(List.of("General", 60.0, 25L, 15L), tabla.getTotales());

        SeccionInformeDTO porEstado = tablaDiciembre("cumplimiento_reposiciones", List.of("tipo_solicitud", "categoria"), null);
        assertEquals(List.of("Tipo de pedido", "Medicación", "Curación", "General"), porEstado.getColumnas());
        assertEquals(List.of(List.of("Pedido de móvil", 50.0, 100.0, 75.0), List.of("Solicitud interna", 0.0, "sin casos", 0.0)),
                porEstado.getFilas());
    }

    // ─── Etapa 3: estado actual de los móviles ───────────────────────────

    private static Movil movilConDatos(long id, String numero, TipoMovil tipo, Integer anio, Integer km) {
        Movil m = movil(numero, EstadoMovil.OPERATIVO, tipo, "Base Norte");
        m.setId(id);
        m.setAnio(anio);
        m.setKilometrajeActual(km);
        return m;
    }

    @Test
    void faltantesFrenteAlStockEstandarPorMovilIncluyeLosCompletos() {
        when(movilService.listarTodos()).thenReturn(List.of(
                movilConDatos(1, "M-01", TipoMovil.AMBULANCIA_UTIM, 2022, 45000),
                movilConDatos(2, "M-02", TipoMovil.AMBULANCIA_UTIM, 2020, 90000),
                movilConDatos(3, "M-03", TipoMovil.VEHICULO_APOYO, 2024, 10000),
                movilConDatos(4, "M-04", TipoMovil.AMBULANCIA_UTIM, 2024, 10000)));
        when(datos.listarStockEstandar()).thenReturn(List.of(
                new DatosMetricasIaService.EstandarParaMetricas("AMBULANCIA_UTIM", 10L, "Gasas", "CURACION", 10),
                new DatosMetricasIaService.EstandarParaMetricas("AMBULANCIA_UTIM", 20L, "Adrenalina", "MEDICACION", 5)));
        when(datos.listarInventarioMoviles()).thenReturn(List.of(
                new DatosMetricasIaService.InventarioParaMetricas(1L, 10L, 4),
                new DatosMetricasIaService.InventarioParaMetricas(1L, 20L, 7),
                new DatosMetricasIaService.InventarioParaMetricas(4L, 10L, 10),
                new DatosMetricasIaService.InventarioParaMetricas(4L, 20L, 5)));

        SeccionInformeDTO porMovil = tablaDiciembre("faltantes_stock_movil", null, null);
        assertEquals(List.of("Móvil", "Unidades faltantes"), porMovil.getColumnas());
        // M-02 no tiene nada cargado: le faltan 10 gasas y 5 adrenalinas. A M-01 le faltan 6 gasas (sobra adrenalina).
        // M-04 está completo. M-03 no figura: su tipo no tiene stock estándar, no se puede decir que esté completo.
        assertEquals(List.of(List.of("M-02", 15L), List.of("M-01", 6L), List.of("M-04", 0L)), porMovil.getFilas());
        assertEquals(List.of("Total", 21L), porMovil.getTotales());

        // Filtrar por tipo no suma, con 0, los móviles de otros tipos.
        when(datos.listarStockEstandar()).thenReturn(List.of(
                new DatosMetricasIaService.EstandarParaMetricas("AMBULANCIA_UTIM", 10L, "Gasas", "CURACION", 10),
                new DatosMetricasIaService.EstandarParaMetricas("VEHICULO_APOYO", 10L, "Gasas", "CURACION", 2)));
        SeccionInformeDTO soloApoyo = tablaDiciembre("faltantes_stock_movil", null, Map.of("tipo_movil", "VEHICULO_APOYO"));
        assertEquals(List.of(List.of("M-03", 2L)), soloApoyo.getFilas());

        SeccionInformeDTO porInsumo = tablaDiciembre("faltantes_stock_movil", List.of("insumo"), null);
        assertEquals(List.of(List.of("Gasas", 18L)), porInsumo.getFilas());
    }

    @Test
    void sinGuardiasActivasNoEsFaltaDeDatosPeroSinIncidentesSi() {
        when(datos.listarGuardiasActivas()).thenReturn(List.of());
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(List.of());

        assertFalse(catalogo.consultar(consulta("guardias_activas", null, null, null, null), null, null).sinDatos());
        assertTrue(catalogo.consultar(consulta("incidentes_por_prioridad", null, null, null, null), null, null).sinDatos());
    }

    @Test
    void guardiasActivasPorTipoSinPersonas() {
        when(datos.listarGuardiasActivas()).thenReturn(List.of(
                new DatosMetricasIaService.GuardiaActivaParaMetricas("MOVIL", "7-19", "M-01"),
                new DatosMetricasIaService.GuardiaActivaParaMetricas("MOVIL", "7-19", "M-02"),
                new DatosMetricasIaService.GuardiaActivaParaMetricas("CENTRAL", "7-19", null)));

        SeccionInformeDTO tabla = tablaDiciembre("guardias_activas", null, null);

        assertEquals(List.of(List.of("Guardia de móvil", 2L), List.of("Guardia central", 1L)), tabla.getFilas());
        assertThrows(IllegalArgumentException.class, () -> tablaDiciembre("guardias_activas", List.of("persona"), null));
    }

    @Test
    void equiposAsignadosPorMovilIncluyeLosQueNoTienen() {
        when(movilService.listarTodos()).thenReturn(List.of(
                movilConDatos(1, "M-01", TipoMovil.AMBULANCIA_UTIM, 2022, 45000),
                movilConDatos(2, "M-02", TipoMovil.AMBULANCIA_UTIM, 2020, 90000)));
        when(datos.listarEquiposAsignados()).thenReturn(List.of(
                new DatosMetricasIaService.EquipoAsignadoParaMetricas("M-01", "RESPIRADOR", "Respirador", "OPERATIVO"),
                new DatosMetricasIaService.EquipoAsignadoParaMetricas("M-01", "CARDIODESFIBRILADOR", "Cardiodesfibrilador", "OPERATIVO")));

        SeccionInformeDTO tabla = tablaDiciembre("equipos_por_movil", null, null);

        assertEquals(List.of("Móvil", "Equipos"), tabla.getColumnas());
        assertEquals(List.of(List.of("M-01", 2L), List.of("M-02", 0L)), tabla.getFilas());
    }

    @Test
    void kilometrajeYAntiguedadPorMovilYPromedioDeLaFlota() {
        when(movilService.listarTodos()).thenReturn(List.of(
                movilConDatos(1, "M-01", TipoMovil.AMBULANCIA_UTIM, 2022, 45000),
                movilConDatos(2, "M-02", TipoMovil.AMBULANCIA_UTIM, 2020, 90000),
                movilConDatos(3, "M-03", TipoMovil.VEHICULO_APOYO, 2025, 12000)));

        SeccionInformeDTO km = tablaDiciembre("kilometraje_moviles", List.of("tipo_movil"), null);
        assertEquals(List.of("Tipo de móvil", "Promedio (km)", "Mediana (km)", "Móviles"), km.getColumnas());
        assertEquals(List.of(List.of("Ambulancia UTIM", 67500.0, 67500.0, 2L), List.of("Vehículo de apoyo", 12000.0, 12000.0, 1L)),
                km.getFilas());
        assertEquals(List.of("General", 49000.0, 45000.0, 3L), km.getTotales());

        // El reloj del test está en 2026: 4, 6 y 1 años.
        SeccionInformeDTO antiguedad = tablaDiciembre("antiguedad_moviles", null, null);
        assertEquals(List.of(List.of("M-01", 4.0, 4.0, 1L), List.of("M-02", 6.0, 6.0, 1L), List.of("M-03", 1.0, 1.0, 1L)),
                antiguedad.getFilas());
        assertEquals(List.of("General", 3.7, 4.0, 3L), antiguedad.getTotales());
    }

    @Test
    void guardiasPorMovilConLasCentralesAparte() {
        LocalDateTime inicio = LocalDateTime.parse("2026-12-10T10:00");
        when(tableroService.listarGuardiasParaMetricas(any(), any())).thenReturn(List.of(
                new TableroService.GuardiaParaMetricas(inicio, "sperez", "Sofía Pérez", "ENF", "MOVIL", 12, "7-19", "M-01"),
                new TableroService.GuardiaParaMetricas(inicio, "sperez", "Sofía Pérez", "ENF", "MOVIL", 12, "7-19", "M-02"),
                new TableroService.GuardiaParaMetricas(inicio, "sperez", "Sofía Pérez", "ENF", "CENTRAL", 12, "7-19", null)));
        when(tableroService.listarPersonalParaMetricas()).thenReturn(List.of(
                new TableroService.PersonaParaMetricas("sperez", "Sofía Pérez", "ENF")));
        when(datos.listarCierresDeGuardia(any(), any())).thenReturn(List.of(
                new DatosMetricasIaService.CierreGuardiaParaMetricas(inicio, "FINALIZADA", false, false, "MOVIL", "7-19", "ENF", "M-01"),
                new DatosMetricasIaService.CierreGuardiaParaMetricas(inicio, "FINALIZADA", false, true, "MOVIL", "7-19", "ENF", "M-01"),
                new DatosMetricasIaService.CierreGuardiaParaMetricas(inicio, "FINALIZADA", false, false, "CENTRAL", "7-19", "JEF", null)));

        SeccionInformeDTO horas = tablaDiciembre("horas_guardia_por_persona", List.of("persona", "movil"), null);
        assertEquals(List.of("Persona", "M-01", "M-02", "Sin móvil (guardia central)", "Total"), horas.getColumnas());
        assertEquals(List.of(List.of("Sofía Pérez", 12L, 12L, 12L, 36L)), horas.getFilas());

        SeccionInformeDTO porMovil = tablaDiciembre("guardias_por_cierre", List.of("movil", "turno"), null);
        assertEquals(List.of(List.of("M-01", 2L, 2L), List.of("Sin móvil (guardia central)", 1L, 1L)), porMovil.getFilas());
    }

    @Test
    void guardiasPorPersonaCuentaLasGuardiasFiltraPorTurnoEIncluyeAQuienNoHizo() {
        LocalDateTime inicio = LocalDateTime.parse("2026-12-10T10:00");
        when(tableroService.listarGuardiasParaMetricas(any(), any())).thenReturn(List.of(
                new TableroService.GuardiaParaMetricas(inicio, "sperez", "Sofía Pérez", "ENF", "MOVIL", 24, "7-7"),
                new TableroService.GuardiaParaMetricas(inicio, "sperez", "Sofía Pérez", "ENF", "MOVIL", 24, "7-7"),
                new TableroService.GuardiaParaMetricas(inicio, "sperez", "Sofía Pérez", "ENF", "MOVIL", 12, "7-19"),
                new TableroService.GuardiaParaMetricas(inicio, "lgomez", "Laura Gómez", "ENF", "MOVIL", 24, "7-7")));
        when(tableroService.listarPersonalParaMetricas()).thenReturn(List.of(
                new TableroService.PersonaParaMetricas("sperez", "Sofía Pérez", "ENF"),
                new TableroService.PersonaParaMetricas("lgomez", "Laura Gómez", "ENF"),
                new TableroService.PersonaParaMetricas("aruiz", "Ana Ruiz", "ENF")));

        SeccionInformeDTO todas = tablaDiciembre("guardias_por_persona", null, Map.of("rol", "ENF"));
        assertEquals(List.of("Persona", "Guardias"), todas.getColumnas());
        assertEquals(List.of(List.of("Sofía Pérez", 3L), List.of("Laura Gómez", 1L), List.of("Ana Ruiz", 0L)), todas.getFilas());
        assertEquals(List.of("Total", 4L), todas.getTotales());

        SeccionInformeDTO de24 = tablaDiciembre("guardias_por_persona", null, Map.of("rol", "ENF", "turno", "7-7"));
        assertEquals(List.of(List.of("Sofía Pérez", 2L), List.of("Laura Gómez", 1L), List.of("Ana Ruiz", 0L)), de24.getFilas());
    }

    // ─── Período por defecto ─────────────────────────────────────────────

    @Test
    void sinPeriodoUsaElFiltroDelTableroYSinFiltroLosUltimos30Dias() {
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(List.of());

        ConsultaMetricaDTO delTablero = catalogo.consultar(consulta("incidentes_por_estado", null, null, null, null),
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)).getConsulta();
        assertEquals(LocalDate.of(2026, 11, 1), delTablero.getDesde());
        assertEquals(LocalDate.of(2026, 11, 30), delTablero.getHasta());

        ConsultaMetricaDTO ultimos30 = catalogo.consultar(consulta("incidentes_por_estado", null, null, null, null),
                null, null).getConsulta();
        assertEquals(LocalDate.of(2026, 11, 18), ultimos30.getDesde());
        assertEquals(LocalDate.of(2026, 12, 17), ultimos30.getHasta());
    }

    @Test
    void conSoloDesdeEnElFiltroDelTableroCuentaHastaHoy() {
        // Code review: antes se cortaba en desde + 29 días mientras a la IA se le decía "hasta hoy".
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(List.of());

        ConsultaMetricaDTO usada = catalogo.consultar(consulta("incidentes_por_estado", null, null, null, null),
                LocalDate.of(2026, 3, 1), null).getConsulta();

        assertEquals(LocalDate.of(2026, 3, 1), usada.getDesde());
        assertEquals(LocalDate.of(2026, 12, 17), usada.getHasta());
    }

    @Test
    void sinDesdeOConUnFiltroDeMasDe366DiasSeTomanLosUltimos366DiasDelFiltro() {
        assertEquals(new CatalogoMetricasIa.Periodo(LocalDate.of(2025, 11, 30), LocalDate.of(2026, 11, 30)),
                catalogo.periodoPorDefecto(null, LocalDate.of(2026, 11, 30)));
        assertEquals(new CatalogoMetricasIa.Periodo(LocalDate.of(2025, 12, 17), LocalDate.of(2026, 12, 17)),
                catalogo.periodoPorDefecto(LocalDate.of(2024, 1, 1), LocalDate.of(2026, 12, 17)));
        assertEquals(new CatalogoMetricasIa.Periodo(LocalDate.of(2026, 11, 18), LocalDate.of(2026, 12, 17)),
                catalogo.periodoPorDefecto(null, null));
    }

    @Test
    void unaConsultaConSoloDesdeCuentaHastaHoy() {
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(List.of());

        ConsultaMetricaDTO usada = catalogo.consultar(consulta("incidentes_por_estado", null, null,
                LocalDate.of(2026, 6, 1), null), null, null).getConsulta();

        assertEquals(LocalDate.of(2026, 12, 17), usada.getHasta());
    }

    @Test
    void sinDatosEnElPeriodoDevuelveLaTablaVaciaConTotalCero() {
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(List.of());

        CatalogoMetricasIa.ResultadoMetrica resultado = catalogo.consultar(consulta("incidentes_por_periodo", null, null,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5)), null, null);

        assertTrue(resultado.getTabla().getFilas().isEmpty());
        assertEquals(List.of("Total", 0L), resultado.getTabla().getTotales());
        assertTrue(resultado.sinDatos());
    }

    // ─── Validación ──────────────────────────────────────────────────────

    private String error(ConsultaMetricaDTO consulta) {
        return assertThrows(IllegalArgumentException.class, () -> catalogo.consultar(consulta, null, null)).getMessage();
    }

    @Test
    void rechazaMetricasDimensionesYFiltrosFueraDelCatalogo() {
        assertTrue(error(consulta("pacientes_por_nombre", null, null, null, null))
                .startsWith("La métrica 'pacientes_por_nombre' no está en el catálogo"));
        assertTrue(error(consulta("incidentes_por_periodo", List.of("motivo"), null, null, null))
                .startsWith("No se puede agrupar 'Incidentes por período' por 'motivo'"));
        assertTrue(error(consulta("incidentes_por_periodo", List.of("dia", "direccion"), null, null, null))
                .startsWith("No se puede desglosar 'Incidentes por período' por 'direccion'"));
        assertTrue(error(consulta("incidentes_por_periodo", null, Map.of("paciente", "Pérez"), null, null))
                .startsWith("No se puede filtrar 'Incidentes por período' por 'paciente'"));
        assertTrue(error(consulta("incidentes_por_periodo", null, Map.of("prioridad", "urgentísima"), null, null))
                .startsWith("Valor de filtro inválido para 'prioridad'"));
        verifyNoInteractions(incidenteService);
    }

    @Test
    void rechazaRangosDeFechaInvalidos() {
        assertEquals("La fecha desde no puede ser posterior a la fecha hasta",
                error(consulta("incidentes_por_periodo", null, null, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1))));
        assertEquals("El período puede abarcar hasta 366 días",
                error(consulta("incidentes_por_periodo", null, null, LocalDate.of(2025, 1, 1), LocalDate.of(2026, 12, 1))));
        verifyNoInteractions(incidenteService);
    }

    // ─── Guardia del Despachador ───

    private static IncidenteService.IncidenteParaMetricas conDespacho(String despachador, String guardia) {
        return new IncidenteService.IncidenteParaMetricas(LocalDateTime.parse("2026-12-10T15:00"),
                PrioridadIncidente.ALTA, EstadoIncidente.FINALIZADO, "M-01", "Base Central", despachador, guardia);
    }

    @Test
    void incidentesPorGuardiaDeDespachoCuentaLosRegistradosEnCadaGuardiaYLosAnterioresAparte() {
        List<IncidenteService.IncidenteParaMetricas> incidentes = new ArrayList<>();
        incidentes.addAll(repetir(3, conDespacho("Paula Domínguez", "Paula Domínguez · turno 7-19 del 10/12/2026")));
        incidentes.addAll(repetir(2, conDespacho("Carlos Vega", "Carlos Vega · turno 19-7 del 10/12/2026")));
        incidentes.add(conDespacho(null, null));
        when(incidenteService.listarParaMetricas(any(), any())).thenReturn(incidentes);

        SeccionInformeDTO porGuardia = tabla(consulta("incidentes_por_guardia_despacho", null, null,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17)));
        SeccionInformeDTO porDespachador = tabla(consulta("incidentes_por_guardia_despacho", List.of("despachador"), null,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 17)));

        assertEquals(List.of("Guardia de despacho", "Cantidad"), porGuardia.getColumnas());
        assertEquals(List.of("Paula Domínguez · turno 7-19 del 10/12/2026", 3L), porGuardia.getFilas().get(0));
        assertEquals(List.of("Carlos Vega · turno 19-7 del 10/12/2026", 2L), porGuardia.getFilas().get(1));
        assertEquals(List.of("Sin guardia registrada", 1L), porGuardia.getFilas().get(2));
        assertEquals(List.of("Total", 6L), porGuardia.getTotales());
        assertTrue(porDespachador.getFilas().contains(List.of("Paula Domínguez", 3L)));
        assertTrue(porDespachador.getFilas().contains(List.of("Carlos Vega", 2L)));
        assertEquals(List.of("Total", 6L), porDespachador.getTotales());
    }

    @Test
    void lasGuardiasDeDespachoTienenSuPropioTipoDeGuardia() {
        assertEquals("Guardia de despacho", CatalogoMetricasIa.ETIQUETA_TIPO_GUARDIA.get("DESPACHO"));
    }
}
