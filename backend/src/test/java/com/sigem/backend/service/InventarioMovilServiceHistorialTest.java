package com.sigem.backend.service;

import com.sigem.backend.dto.ConsumoInsumoDTO;
import com.sigem.backend.model.ConsumoInsumo;
import com.sigem.backend.model.Insumo;
import com.sigem.backend.model.Movil;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.ConsumoInsumoRepository;
import com.sigem.backend.repository.ControlMovilItemRepository;
import com.sigem.backend.repository.ControlMovilRepository;
import com.sigem.backend.repository.GuardiaRepository;
import com.sigem.backend.repository.IncidenteRepository;
import com.sigem.backend.repository.InsumoRepository;
import com.sigem.backend.repository.MovilInsumoRepository;
import com.sigem.backend.repository.MovimientoDepositoCentralRepository;
import com.sigem.backend.repository.SolicitudReposicionGestionRepository;
import com.sigem.backend.repository.SolicitudReposicionItemRepository;
import com.sigem.backend.repository.SolicitudReposicionRepository;
import com.sigem.backend.repository.StockDepositoCentralRepository;
import com.sigem.backend.repository.StockEstandarMovilRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Historial de uso del inventario del móvil: cada enfermero ve solo sus propios registros. */
class InventarioMovilServiceHistorialTest {

    private ConsumoInsumoRepository consumoInsumoRepository;
    private GuardiaRepository guardiaRepository;
    private InventarioMovilService service;

    @BeforeEach
    void setUp() {
        consumoInsumoRepository = mock(ConsumoInsumoRepository.class);
        guardiaRepository = mock(GuardiaRepository.class);
        service = new InventarioMovilService(mock(StockEstandarMovilRepository.class), mock(MovilInsumoRepository.class),
                guardiaRepository, mock(InsumoRepository.class), mock(IncidenteRepository.class),
                consumoInsumoRepository, mock(SolicitudReposicionRepository.class),
                mock(SolicitudReposicionItemRepository.class), mock(StockDepositoCentralRepository.class),
                mock(MovimientoDepositoCentralRepository.class), mock(EquiposOperativosMovilService.class),
                mock(ControlMovilRepository.class), mock(ControlMovilItemRepository.class),
                mock(SolicitudReposicionGestionRepository.class), mock(NotificacionService.class));
    }

    @Test
    void elHistorialDeUsoDeUnEnfermeroTraeSoloSusRegistros() {
        Usuario camila = enfermero(7L, "csuarez", "Camila", "Suárez");
        when(consumoInsumoRepository.findByEnfermeroIdOrderByFechaDesc(7L))
                .thenReturn(List.of(consumo(camila, "M-01"), consumo(camila, "M-03")));

        List<ConsumoInsumoDTO> historial = service.obtenerHistorialDeMiMovil(camila);

        assertEquals(2, historial.size());
        assertEquals(List.of("M-01", "M-03"), historial.stream().map(ConsumoInsumoDTO::getMovilNumeroInterno).toList());
        historial.forEach(dto -> assertEquals("Camila Suárez", dto.getEnfermeroNombre()));
        verify(consumoInsumoRepository, never()).findByMovilIdOrderByFechaDesc(any());
        // Sus registros se ven aunque no tenga una guardia activa.
        verify(guardiaRepository, never()).findByEnfermeroUsernameAndEstado(any(), any());
    }

    private static Usuario enfermero(Long id, String username, String nombre, String apellido) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setUsername(username);
        usuario.setNombre(nombre);
        usuario.setApellido(apellido);
        return usuario;
    }

    private static ConsumoInsumo consumo(Usuario enfermero, String movilInterno) {
        Insumo insumo = new Insumo();
        insumo.setNombre("Gasas");
        Movil movil = new Movil();
        movil.setNumeroInterno(movilInterno);
        ConsumoInsumo consumo = new ConsumoInsumo();
        consumo.setInsumo(insumo);
        consumo.setMovil(movil);
        consumo.setEnfermero(enfermero);
        consumo.setCantidad(2);
        consumo.setLoteId("L-" + movilInterno);
        consumo.setFecha(LocalDateTime.parse("2026-12-20T10:00:00"));
        return consumo;
    }
}
