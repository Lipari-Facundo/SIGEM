package com.sigem.backend.service;

import com.sigem.backend.model.CategoriaInsumo;
import com.sigem.backend.model.EquipoMedico;
import com.sigem.backend.model.EstadoEquipoMedico;
import com.sigem.backend.model.EstadoReposicion;
import com.sigem.backend.model.Insumo;
import com.sigem.backend.model.SolicitudReposicion;
import com.sigem.backend.model.StockDepositoCentral;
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

@ExtendWith(MockitoExtension.class)
class TableroServiceTest {

    @Mock private StockDepositoCentralRepository stockRepository;
    @Mock private SolicitudReposicionRepository solicitudRepository;
    @Mock private EquipoMedicoRepository equipoRepository;

    private TableroService service;

    @BeforeEach
    void setUp() {
        service = new TableroService(stockRepository, solicitudRepository, equipoRepository);
        lenient().when(stockRepository.findByActivoTrueAndInsumoActivoTrueOrderByInsumoCategoriaAscInsumoNombreAsc())
                .thenReturn(List.of(stock("Gasas", 0, 10), stock("Guantes", 4, 10), stock("Suero", 50, 10)));
        lenient().when(equipoRepository.findAll()).thenReturn(List.of(
                equipo("Desfibrilador", EstadoEquipoMedico.FUNCIONANDO),
                equipo("Monitor", EstadoEquipoMedico.EN_MANTENIMIENTO),
                equipo("Aspirador", EstadoEquipoMedico.MANTENIMIENTO)));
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

    private static EquipoMedico equipo(String nombre, EstadoEquipoMedico estado) {
        EquipoMedico e = new EquipoMedico();
        e.setNombre(nombre);
        e.setEstado(estado);
        return e;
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
    void unificaLosEstadosDeMantenimientoDeLosEquipos() {
        lenient().when(solicitudRepository.findAll()).thenReturn(List.of());

        Map<String, Object> equipos = (Map<String, Object>) service.resumen(null, null).get("equipos");

        assertEquals(3, equipos.get("total"));
        assertEquals(2L, ((Map<String, Long>) equipos.get("porEstado")).get("EN_MANTENIMIENTO"));
        assertEquals(2, ((List<?>) equipos.get("fueraDeServicio")).size());
    }
}
