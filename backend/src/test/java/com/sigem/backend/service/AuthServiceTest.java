package com.sigem.backend.service;

import com.sigem.backend.dto.LoginRequestDTO;
import com.sigem.backend.dto.LoginResponseDTO;
import com.sigem.backend.exception.CredencialesInvalidasException;
import com.sigem.backend.exception.CuentaBloqueadaException;
import com.sigem.backend.model.Rol;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.UsuarioRepository;
import com.sigem.backend.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Instant AHORA = Instant.parse("2026-12-07T15:00:00Z");

    @Mock private AuthenticationManager authenticationManager;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private JwtUtil jwtUtil;
    @Mock private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    private AuthService service;
    private Usuario usuario;

    @BeforeEach
    void setUp() {
        service = new AuthService(authenticationManager, usuarioRepository, jwtUtil, passwordEncoder,
                Clock.fixed(AHORA, ZoneOffset.UTC));
        usuario = new Usuario();
        usuario.setId(1L);
        usuario.setUsername("enf1");
        usuario.setRol(Rol.ENF);
        usuario.setNombre("Ana");
        usuario.setApellido("Paz");
    }

    private LoginRequestDTO login(String username, String password) {
        LoginRequestDTO dto = new LoginRequestDTO();
        dto.setUsername(username);
        dto.setPassword(password);
        return dto;
    }

    @Test
    void contrasenaIncorrectaSumaUnIntentoYDevuelveMensajeGenerico() {
        when(usuarioRepository.findByUsername("enf1")).thenReturn(Optional.of(usuario));
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        CredencialesInvalidasException ex = assertThrows(CredencialesInvalidasException.class,
                () -> service.login(login("enf1", "mala")));

        assertEquals("Usuario o contraseña incorrectos", ex.getMessage());
        assertEquals(1, usuario.getIntentosFallidos());
        verify(usuarioRepository).save(usuario);
    }

    @Test
    void quintoIntentoFallidoBloqueaLaCuentaQuinceMinutos() {
        usuario.setIntentosFallidos(4);
        when(usuarioRepository.findByUsername("enf1")).thenReturn(Optional.of(usuario));
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        assertThrows(CuentaBloqueadaException.class, () -> service.login(login("enf1", "mala")));

        assertEquals(AHORA.plus(Duration.ofMinutes(15)), usuario.getBloqueadoHasta());
        assertEquals(0, usuario.getIntentosFallidos());
    }

    @Test
    void cuentaBloqueadaRechazaInclusoConContrasenaCorrectaSinConsultarCredenciales() {
        usuario.setBloqueadoHasta(AHORA.plus(Duration.ofMinutes(10)));
        when(usuarioRepository.findByUsername("enf1")).thenReturn(Optional.of(usuario));

        CuentaBloqueadaException ex = assertThrows(CuentaBloqueadaException.class,
                () -> service.login(login("enf1", "buena")));

        assertEquals("Cuenta bloqueada por intentos fallidos. Probá de nuevo en 10 minutos.", ex.getMessage());
        verify(authenticationManager, never()).authenticate(any());
    }

    @Test
    void loginCorrectoReiniciaIntentosYBloqueoVencido() {
        usuario.setIntentosFallidos(3);
        usuario.setBloqueadoHasta(AHORA.minus(Duration.ofMinutes(1)));
        when(usuarioRepository.findByUsername("enf1")).thenReturn(Optional.of(usuario));
        when(jwtUtil.generateToken(usuario)).thenReturn("token");

        LoginResponseDTO respuesta = service.login(login("enf1", "buena"));

        assertEquals("token", respuesta.getToken());
        assertEquals(0, usuario.getIntentosFallidos());
        assertNull(usuario.getBloqueadoHasta());
        verify(usuarioRepository).save(usuario);
    }

    @Test
    void usuarioInexistenteYUsuarioDesactivadoDanElMismoMensajeQueContrasenaIncorrecta() {
        when(usuarioRepository.findByUsername("nadie")).thenReturn(Optional.empty());
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));
        CredencialesInvalidasException inexistente = assertThrows(CredencialesInvalidasException.class,
                () -> service.login(login("nadie", "x")));

        usuario.setActivo(false);
        when(usuarioRepository.findByUsername("enf1")).thenReturn(Optional.of(usuario));
        doThrow(new DisabledException("User is disabled")).when(authenticationManager).authenticate(any());
        CredencialesInvalidasException desactivado = assertThrows(CredencialesInvalidasException.class,
                () -> service.login(login("enf1", "x")));

        assertEquals(inexistente.getMessage(), desactivado.getMessage());
    }

    @Test
    void unUsuarioInactivoConLaContrasenaCorrectaRecibeElAvisoDeContactarAlAdministrador() {
        usuario.setActivo(false);
        usuario.setPassword("hash");
        when(usuarioRepository.findByUsername("enf1")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("buena", "hash")).thenReturn(true);

        com.sigem.backend.exception.CuentaInactivaException ex = assertThrows(
                com.sigem.backend.exception.CuentaInactivaException.class, () -> service.login(login("enf1", "buena")));

        org.junit.jupiter.api.Assertions.assertTrue(ex.getMessage().contains("administrador"), ex.getMessage());
        verify(authenticationManager, never()).authenticate(any());
    }

    @Test
    void unUsuarioInactivoConLaContrasenaIncorrectaRecibeElMensajeGenerico() {
        usuario.setActivo(false);
        usuario.setPassword("hash");
        when(usuarioRepository.findByUsername("enf1")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("mala", "hash")).thenReturn(false);
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        assertThrows(CredencialesInvalidasException.class, () -> service.login(login("enf1", "mala")));
    }

    @Test
    void unUsuarioInactivoTambienSeBloqueaTrasCincoIntentosFallidos() {
        // Sin bloqueo, el aviso de "inactivo" serviría para adivinar su contraseña sin límite.
        usuario.setActivo(false);
        usuario.setPassword("hash");
        usuario.setIntentosFallidos(4);
        when(usuarioRepository.findByUsername("enf1")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("mala", "hash")).thenReturn(false);
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        assertThrows(CuentaBloqueadaException.class, () -> service.login(login("enf1", "mala")));

        assertEquals(AHORA.plus(Duration.ofMinutes(15)), usuario.getBloqueadoHasta());
    }

    @Test
    void unUsuarioInactivoBloqueadoNoRecibeElAvisoAunqueAcierteLaContrasena() {
        usuario.setActivo(false);
        usuario.setPassword("hash");
        usuario.setBloqueadoHasta(AHORA.plus(Duration.ofMinutes(10)));
        when(usuarioRepository.findByUsername("enf1")).thenReturn(Optional.of(usuario));

        assertThrows(CuentaBloqueadaException.class, () -> service.login(login("enf1", "buena")));
    }
}
