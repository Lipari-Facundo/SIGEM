package com.sigem.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sigem.backend.dto.UsuarioDTO;
import com.sigem.backend.exception.ResourceConflictException;
import com.sigem.backend.model.Rol;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.MantenimientoEquipoRepository;
import com.sigem.backend.repository.MovimientoEquipoRepository;
import com.sigem.backend.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private MovimientoEquipoRepository movimientoEquipoRepository;
    @Mock private MantenimientoEquipoRepository mantenimientoEquipoRepository;

    private UsuarioService service;
    private Usuario existente;

    @BeforeEach
    void setUp() {
        service = new UsuarioService(usuarioRepository, passwordEncoder,
                movimientoEquipoRepository, mantenimientoEquipoRepository);
        existente = new Usuario();
        existente.setId(7L);
        existente.setUsername("enf1");
        existente.setPassword("hash");
        existente.setNombre("Ana");
        existente.setApellido("Paz");
        existente.setDni("30111222");
        existente.setEmail("ana@sigem.test");
        existente.setTelefono("1155550000");
        existente.setFechaNacimiento(LocalDate.of(1990, 5, 1));
        existente.setDomicilio("Calle 123");
        existente.setFotoPerfil("data:image/png;base64,AAA");
        existente.setRol(Rol.ENF);
        existente.setDisponible(false);
        lenient().when(usuarioRepository.findById(7L)).thenReturn(Optional.of(existente));
        lenient().when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void modificarDesdeElFormularioDelAdminNoBorraLosCamposQueNoSeEnvian() {
        UsuarioDTO dto = new UsuarioDTO();
        dto.setNombre("Ana María");
        dto.setApellido("Paz");
        dto.setEmail("ana@sigem.test");
        dto.setRol(Rol.ENF);

        Usuario resultado = service.modificar(7L, dto);

        assertEquals("Ana María", resultado.getNombre());
        assertEquals(LocalDate.of(1990, 5, 1), resultado.getFechaNacimiento());
        assertEquals("Calle 123", resultado.getDomicilio());
        assertEquals("data:image/png;base64,AAA", resultado.getFotoPerfil());
        assertEquals("1155550000", resultado.getTelefono());
        assertFalse(resultado.isDisponible());
        assertEquals("hash", resultado.getPassword());
    }

    @Test
    void modificarRechazaUnEmailQueYaUsaOtroUsuario() {
        UsuarioDTO dto = new UsuarioDTO();
        dto.setEmail("otro@sigem.test");
        when(usuarioRepository.existsByEmail("otro@sigem.test")).thenReturn(true);

        assertThrows(ResourceConflictException.class, () -> service.modificar(7L, dto));
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void elPerfilPropioNoPuedeCambiarEmailNiDni() {
        UsuarioDTO dto = new UsuarioDTO();
        dto.setTelefono("1166660000");
        dto.setEmail("nuevo@sigem.test");
        dto.setDni("99999999");

        Usuario resultado = service.modificarPerfil(7L, dto);

        assertEquals("1166660000", resultado.getTelefono());
        assertEquals("ana@sigem.test", resultado.getEmail());
        assertEquals("30111222", resultado.getDni());
        assertEquals("Ana", resultado.getNombre());
    }

    @Test
    void cambiarEstadoSinIndicarActivoEsUnErrorDeValidacion() {
        assertThrows(IllegalArgumentException.class, () -> service.cambiarEstado(7L, null));
    }

    @Test
    void laRespuestaJsonDeUnUsuarioNoIncluyeLaContrasenaNiElBloqueo() throws Exception {
        existente.setIntentosFallidos(2);
        String json = new ObjectMapper().registerModule(new JavaTimeModule()).writeValueAsString(existente);

        assertFalse(json.contains("password"), json);
        assertFalse(json.contains("hash"), json);
        assertFalse(json.contains("intentosFallidos"), json);
        assertFalse(json.contains("bloqueadoHasta"), json);
    }

    // ── Contraseña temporal y primer ingreso ─────────────────────────────

    private static final String POLITICA = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,}$";

    private UsuarioDTO nuevoUsuario() {
        UsuarioDTO dto = new UsuarioDTO();
        dto.setUsername("nuevo");
        dto.setNombre("Nora");
        dto.setApellido("Sosa");
        dto.setDni("30999888");
        dto.setEmail("nora@sigem.test");
        dto.setRol(Rol.ENF);
        dto.setPassword("LaEscribioElAdmin1");
        return dto;
    }

    @Test
    void crearGeneraUnaContrasenaTemporalYExigeCambiarlaEnElPrimerIngreso() {
        when(passwordEncoder.encode(any())).thenAnswer(inv -> "hash-" + inv.getArgument(0));

        UsuarioService.UsuarioConCredenciales creado = service.crear(nuevoUsuario());

        String temporal = creado.passwordTemporal();
        assertEquals(12, temporal.length());
        assertTrue(temporal.matches(POLITICA), temporal);
        assertTrue(creado.usuario().isDebeCambiarPassword());
        assertEquals("hash-" + temporal, creado.usuario().getPassword());
        verify(passwordEncoder, never()).encode("LaEscribioElAdmin1");
    }

    @Test
    void lasContrasenasTemporalesCumplenLaPoliticaYNoSeRepiten() {
        java.util.Set<String> generadas = new java.util.HashSet<>();
        for (int i = 0; i < 200; i++) {
            String temporal = UsuarioService.generarPasswordTemporal();
            assertTrue(temporal.matches(POLITICA), temporal);
            generadas.add(temporal);
        }
        assertEquals(200, generadas.size());
    }

    @Test
    void cambiarLaContrasenaTemporalQuitaLaObligacionDeCambiarla() {
        existente.setDebeCambiarPassword(true);
        when(passwordEncoder.matches("Temporal1abc", "hash")).thenReturn(true);
        when(passwordEncoder.encode("NuevaClave1")).thenReturn("hash-nueva");

        service.cambiarPassword(7L, "Temporal1abc", "NuevaClave1");

        assertFalse(existente.isDebeCambiarPassword());
        assertEquals("hash-nueva", existente.getPassword());
    }

    @Test
    void cambiarLaContrasenaConLaActualIncorrectaSeRechaza() {
        existente.setDebeCambiarPassword(true);
        when(passwordEncoder.matches("Otra1234", "hash")).thenReturn(false);

        assertThrows(IllegalArgumentException.class, () -> service.cambiarPassword(7L, "Otra1234", "NuevaClave1"));
        assertTrue(existente.isDebeCambiarPassword());
        assertEquals("hash", existente.getPassword());
    }

    @Test
    void laNuevaContrasenaNoPuedeSerIgualALaTemporal() {
        when(passwordEncoder.matches("Temporal1abc", "hash")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> service.cambiarPassword(7L, "Temporal1abc", "Temporal1abc"));
    }

    @Test
    void laNuevaContrasenaDebeCumplirLaPolitica() {
        when(passwordEncoder.matches("Temporal1abc", "hash")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> service.cambiarPassword(7L, "Temporal1abc", "corta"));
    }

    @Test
    void reenviarCredencialesGeneraOtraTemporalYVuelveAExigirElCambio() {
        when(passwordEncoder.encode(any())).thenAnswer(inv -> "hash-" + inv.getArgument(0));

        UsuarioService.UsuarioConCredenciales credenciales = service.regenerarCredenciales(7L);

        assertTrue(existente.isDebeCambiarPassword());
        assertEquals("hash-" + credenciales.passwordTemporal(), existente.getPassword());
    }

    @Test
    void crearRechazaUsuarioOEmailVacios() {
        UsuarioDTO sinUsuario = nuevoUsuario();
        sinUsuario.setUsername("  ");
        UsuarioDTO sinEmail = nuevoUsuario();
        sinEmail.setEmail("");

        assertThrows(IllegalArgumentException.class, () -> service.crear(sinUsuario));
        assertThrows(IllegalArgumentException.class, () -> service.crear(sinEmail));
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void crearConUsuarioRepetidoEsUnConflicto() {
        when(usuarioRepository.existsByUsername("nuevo")).thenReturn(true);

        assertThrows(ResourceConflictException.class, () -> service.crear(nuevoUsuario()));
    }

    @Test
    void laContrasenaQueEscribeElAdministradorEsTemporal() {
        UsuarioDTO dto = new UsuarioDTO();
        dto.setPassword("Clave1234");
        when(passwordEncoder.encode("Clave1234")).thenReturn("hash-admin");

        service.modificar(7L, dto);

        assertEquals("hash-admin", existente.getPassword());
        assertTrue(existente.isDebeCambiarPassword());
    }

    @Test
    void eliminarUnUsuarioConHistorialLoDaDeBajaSinBorrarlo() {
        existente.setActivo(true);
        when(usuarioRepository.tieneHistorial(7L)).thenReturn(true);

        UsuarioService.ResultadoBaja resultado = service.eliminar(7L);

        assertEquals(UsuarioService.ResultadoBaja.DESACTIVADO, resultado);
        assertFalse(existente.isActivo());
        verify(usuarioRepository, never()).delete(any(Usuario.class));
    }

    @Test
    void eliminarUnUsuarioSinHistorialLoBorra() {
        when(usuarioRepository.tieneHistorial(7L)).thenReturn(false);

        assertEquals(UsuarioService.ResultadoBaja.ELIMINADO, service.eliminar(7L));
        verify(usuarioRepository).delete(existente);
    }

    @Test
    void noSePuedeEliminarAUnAdministrador() {
        existente.setRol(Rol.ADM);

        assertThrows(ResourceConflictException.class, () -> service.eliminar(7L));
        verify(usuarioRepository, never()).delete(any(Usuario.class));
    }

    @Test
    void noSeDaDeBajaAUnUsuarioConGuardiaActivaOIncidentesEnCurso() {
        existente.setActivo(true);
        when(usuarioRepository.tieneTrabajoEnCurso(7L)).thenReturn(true);

        assertThrows(ResourceConflictException.class, () -> service.eliminar(7L));
        assertTrue(existente.isActivo());
        verify(usuarioRepository, never()).delete(any(Usuario.class));
    }
}
