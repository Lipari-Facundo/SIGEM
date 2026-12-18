package com.sigem.backend.service;

import com.sigem.backend.dto.MovilDTO;
import com.sigem.backend.exception.ResourceConflictException;
import com.sigem.backend.model.AsignacionEquipo;
import com.sigem.backend.model.EstadoMovil;
import com.sigem.backend.model.GuardiaEstado;
import com.sigem.backend.model.Movil;
import com.sigem.backend.repository.AsignacionEquipoRepository;
import com.sigem.backend.repository.GuardiaRepository;
import com.sigem.backend.repository.MovilRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MovilServiceTest {

    @Mock private MovilRepository movilRepository;
    @Mock private InventarioMovilService inventarioMovilService;
    @Mock private AsignacionEquipoRepository asignacionEquipoRepository;
    @Mock private GuardiaRepository guardiaRepository;

    private MovilService service;
    private Movil movil;

    @BeforeEach
    void setUp() {
        service = new MovilService(movilRepository, inventarioMovilService, asignacionEquipoRepository, guardiaRepository);
        movil = new Movil();
        movil.setId(7L);
        movil.setNumeroInterno("M-07");
        movil.setPatente("AA123BB");
        movil.setEstado(EstadoMovil.OPERATIVO);
        movil.setEstadoMovil(EstadoMovil.OPERATIVO);
    }

    @Test
    void darDeBajaRegistraFechaYMotivoYDejaElMovilFueraDeServicioSinBorrarlo() {
        when(movilRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(movil));
        when(asignacionEquipoRepository.findByMovilIdAndActivoTrue(7L)).thenReturn(List.of());
        when(guardiaRepository.existsByMovilIdAndEstado(7L, GuardiaEstado.ACTIVA)).thenReturn(false);
        when(movilRepository.save(any(Movil.class))).thenAnswer(invocacion -> invocacion.getArgument(0));

        Movil resultado = service.darDeBaja(7L, "  Siniestro total  ");

        assertTrue(resultado.isDadoDeBaja());
        assertNotNull(resultado.getFechaBaja());
        assertEquals("Siniestro total", resultado.getMotivoBaja());
        assertEquals(EstadoMovil.FUERA_DE_SERVICIO, resultado.getEstadoMovil());
        assertEquals(EstadoMovil.FUERA_DE_SERVICIO, resultado.getEstado());
        verify(movilRepository, never()).delete(any());
    }

    @Test
    void darDeBajaSinMotivoEsUnErrorDeValidacion() {
        assertThrows(IllegalArgumentException.class, () -> service.darDeBaja(7L, "   "));
        verify(movilRepository, never()).save(any());
    }

    @Test
    void noSePuedeDarDeBajaUnMovilQueTieneEquiposMedicosAsignados() {
        when(movilRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(movil));
        when(asignacionEquipoRepository.findByMovilIdAndActivoTrue(7L)).thenReturn(List.of(mock(AsignacionEquipo.class)));

        assertThrows(ResourceConflictException.class, () -> service.darDeBaja(7L, "Venta"));
        verify(movilRepository, never()).save(any());
    }

    @Test
    void noSePuedeDarDeBajaUnMovilConUnaGuardiaEnCurso() {
        when(movilRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(movil));
        when(asignacionEquipoRepository.findByMovilIdAndActivoTrue(7L)).thenReturn(List.of());
        when(guardiaRepository.existsByMovilIdAndEstado(7L, GuardiaEstado.ACTIVA)).thenReturn(true);

        assertThrows(ResourceConflictException.class, () -> service.darDeBaja(7L, "Venta"));
        verify(movilRepository, never()).save(any());
    }

    @Test
    void unMovilYaDadoDeBajaNoSePuedeDarDeBajaDeNuevoNiModificarNiCambiarDeEstado() {
        movil.setFechaBaja(LocalDateTime.now());
        when(movilRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(movil));
        when(movilRepository.findById(7L)).thenReturn(Optional.of(movil));

        assertThrows(ResourceConflictException.class, () -> service.darDeBaja(7L, "Otra vez"));
        assertThrows(ResourceConflictException.class, () -> service.modificar(7L, dtoValido()));
        assertThrows(ResourceConflictException.class, () -> service.cambiarEstado(7L, EstadoMovil.OPERATIVO));
        verify(movilRepository, never()).save(any());
    }

    @Test
    void elListadoYLasMetricasNoIncluyenLosMovilesDadosDeBaja() {
        when(movilRepository.findByFechaBajaIsNull()).thenReturn(List.of(movil));

        assertEquals(List.of(movil), service.listarTodos());
        service.contarPorEstado();

        verify(movilRepository, never()).findAll();
        verify(movilRepository).countByEstadoMovilAndFechaBajaIsNull(EstadoMovil.FUERA_DE_SERVICIO);
    }

    @Test
    void elHistorialDeBajasDevuelveSoloLosMovilesDadosDeBajaDelMasRecienteAlMasViejo() {
        movil.setFechaBaja(LocalDateTime.now());
        movil.setMotivoBaja("Siniestro total");
        when(movilRepository.findByFechaBajaIsNotNullOrderByFechaBajaDesc()).thenReturn(List.of(movil));

        assertEquals(List.of(movil), service.listarDadosDeBaja());
    }

    @Test
    void registrarConLaPatenteDeUnMovilDadoDeBajaExplicaQueEsUnMovilDadoDeBaja() {
        when(movilRepository.existsByPatente("AA123BB")).thenReturn(true);
        when(movilRepository.existsByPatenteAndFechaBajaIsNotNull("AA123BB")).thenReturn(true);

        RuntimeException error = assertThrows(RuntimeException.class, () -> service.registrar(dtoValido()));

        assertTrue(error.getMessage().contains("dado de baja"), error.getMessage());
        verify(movilRepository, never()).save(any());
    }

    private MovilDTO dtoValido() {
        MovilDTO dto = new MovilDTO();
        dto.setTipoMovil(com.sigem.backend.model.TipoMovil.values()[0]);
        dto.setMarca("Renault");
        dto.setModelo("Master");
        dto.setPatente("AA123BB");
        dto.setAnio(2022);
        dto.setNumeroInterno("M-07");
        dto.setFechaRegistro(java.time.LocalDate.now());
        dto.setBaseOperativa("Central");
        return dto;
    }
}
