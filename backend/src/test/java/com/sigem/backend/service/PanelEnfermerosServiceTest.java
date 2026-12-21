package com.sigem.backend.service;

import com.sigem.backend.dto.PanelEnfermeroDTO;
import com.sigem.backend.model.EstadoIncidente;
import com.sigem.backend.model.Guardia;
import com.sigem.backend.model.GuardiaEstado;
import com.sigem.backend.model.Incidente;
import com.sigem.backend.model.Movil;
import com.sigem.backend.model.PrioridadIncidente;
import com.sigem.backend.model.Rol;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.GuardiaRepository;
import com.sigem.backend.repository.IncidenteRepository;
import com.sigem.backend.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PanelEnfermerosServiceTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private GuardiaRepository guardiaRepository;
    @Mock private IncidenteRepository incidenteRepository;

    private PanelEnfermerosService service;

    @BeforeEach
    void setUp() {
        service = new PanelEnfermerosService(usuarioRepository, guardiaRepository, incidenteRepository);
    }

    private Usuario enfermero(long id, String nombre) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setUsername("enf" + id);
        u.setNombre(nombre);
        u.setApellido("Test");
        u.setRol(Rol.ENF);
        u.setActivo(true);
        return u;
    }

    @Test
    void muestraLaGuardiaElMovilYLasUrgenciasDeCadaEnfermeroPrimeroLosQueEstanDeGuardia() {
        Usuario libre = enfermero(1, "Ana");
        Usuario deGuardia = enfermero(2, "Beto");
        Movil movil = new Movil();
        movil.setId(5L);
        movil.setNumeroInterno("M-01");
        movil.setPatente("AB123CD");
        movil.setBaseOperativa("Base Central");
        Guardia guardia = new Guardia();
        guardia.setId(30L);
        guardia.setEnfermero(deGuardia);
        guardia.setMovil(movil);
        guardia.setTurno("7-19");
        guardia.setEstado(GuardiaEstado.ACTIVA);
        guardia.setFechaInicio(LocalDateTime.of(2026, 12, 7, 10, 0));
        Incidente urgencia = new Incidente();
        urgencia.setNumeroIncidente(88L);
        urgencia.setPrioridad(PrioridadIncidente.ALTA);
        urgencia.setEstado(EstadoIncidente.EN_PROCESO);

        when(usuarioRepository.findByRolOrderByApellidoAscNombreAsc(Rol.ENF)).thenReturn(List.of(libre, deGuardia));
        when(guardiaRepository.findByEstadoOrderByFechaInicioDesc(GuardiaEstado.ACTIVA)).thenReturn(List.of(guardia));
        when(incidenteRepository.findByAsignadoAIdAndEstadoIn(eq(1L), anyList())).thenReturn(List.of());
        when(incidenteRepository.findByAsignadoAIdAndEstadoIn(eq(2L), anyList())).thenReturn(List.of(urgencia));

        List<PanelEnfermeroDTO> panel = service.listar();

        assertEquals(2, panel.size());
        PanelEnfermeroDTO primero = panel.get(0);
        assertEquals("Beto Test", primero.nombre());
        assertEquals("Base Central - M-01", primero.guardia().movil());
        assertEquals("ALTA", primero.incidentesActivos().get(0).prioridad());
        assertNull(panel.get(1).guardia());
        assertTrue(panel.get(1).incidentesActivos().isEmpty());
    }
}
