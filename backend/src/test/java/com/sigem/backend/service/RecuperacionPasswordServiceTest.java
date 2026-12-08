package com.sigem.backend.service;

import com.sigem.backend.model.Rol;
import com.sigem.backend.model.TokenRecuperacion;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.TokenRecuperacionRepository;
import com.sigem.backend.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecuperacionPasswordServiceTest {

    private static final Instant AHORA = Instant.parse("2026-12-07T15:00:00Z");

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private TokenRecuperacionRepository tokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private MailService mailService;

    private RecuperacionPasswordService service;
    private Usuario usuario;

    @BeforeEach
    void setUp() {
        service = crear(AHORA);
        usuario = new Usuario();
        usuario.setId(4L);
        usuario.setUsername("enf1");
        usuario.setEmail("enf1@sigem.test");
        usuario.setRol(Rol.ENF);
        usuario.setActivo(true);
        usuario.setPassword("hash-viejo");
        lenient().when(tokenRepository.save(any(TokenRecuperacion.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private RecuperacionPasswordService crear(Instant ahora) {
        return new RecuperacionPasswordService(usuarioRepository, tokenRepository, passwordEncoder, mailService,
                Clock.fixed(ahora, ZoneOffset.UTC), Runnable::run);
    }

    @Test
    void solicitarGuardaSoloElHashDelTokenYEnviaElEnlacePorMail() {
        when(usuarioRepository.findByUsername("enf1")).thenReturn(Optional.of(usuario));
        when(tokenRepository.findByUsuarioIdAndUsadoEnIsNull(4L)).thenReturn(List.of());

        service.solicitar("enf1");

        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(mailService).enviarRecuperacion(any(Usuario.class), token.capture());
        ArgumentCaptor<TokenRecuperacion> guardado = ArgumentCaptor.forClass(TokenRecuperacion.class);
        verify(tokenRepository).save(guardado.capture());
        assertNotEquals(token.getValue(), guardado.getValue().getTokenHash());
        assertEquals(RecuperacionPasswordService.hash(token.getValue()), guardado.getValue().getTokenHash());
        assertEquals(AHORA.plus(RecuperacionPasswordService.VIGENCIA), guardado.getValue().getVenceEn());
        // La contraseña actual no se toca hasta usar el enlace
        assertEquals("hash-viejo", usuario.getPassword());
    }

    @Test
    void conUnUsuarioInexistenteNoSeEnviaNadaNiFalla() {
        when(usuarioRepository.findByUsername("nadie")).thenReturn(Optional.empty());
        when(usuarioRepository.findByEmail("nadie")).thenReturn(Optional.empty());

        service.solicitar("nadie");

        verify(mailService, never()).enviarRecuperacion(any(), anyString());
        verify(tokenRepository, never()).save(any());
    }

    @Test
    void unNuevoPedidoAnulaLosEnlacesAnteriores() {
        TokenRecuperacion anterior = new TokenRecuperacion(usuario, "h", AHORA.minusSeconds(600), AHORA.plusSeconds(1200));
        when(usuarioRepository.findByUsername("enf1")).thenReturn(Optional.of(usuario));
        when(tokenRepository.findByUsuarioIdAndUsadoEnIsNull(4L)).thenReturn(List.of(anterior));

        service.solicitar("enf1");

        assertNotNull(anterior.getUsadoEn());
    }

    @Test
    void restablecerConUnEnlaceValidoCambiaLaContrasenaYLoMarcaUsado() {
        TokenRecuperacion registro = new TokenRecuperacion(usuario, RecuperacionPasswordService.hash("tok"),
                AHORA.minusSeconds(60), AHORA.plusSeconds(600));
        usuario.setDebeCambiarPassword(true);
        when(tokenRepository.findByTokenHash(RecuperacionPasswordService.hash("tok"))).thenReturn(Optional.of(registro));
        when(passwordEncoder.encode("Nueva1234")).thenReturn("hash-nuevo");

        service.restablecer("tok", "Nueva1234");

        assertEquals("hash-nuevo", usuario.getPassword());
        assertFalse(usuario.isDebeCambiarPassword());
        assertEquals(AHORA, registro.getUsadoEn());
    }

    @Test
    void unEnlaceVencidoSeRechaza() {
        TokenRecuperacion registro = new TokenRecuperacion(usuario, RecuperacionPasswordService.hash("tok"),
                AHORA.minusSeconds(3600), AHORA.minusSeconds(1));
        when(tokenRepository.findByTokenHash(RecuperacionPasswordService.hash("tok"))).thenReturn(Optional.of(registro));

        assertThrows(IllegalArgumentException.class, () -> service.restablecer("tok", "Nueva1234"));
        verify(passwordEncoder, never()).encode(anyString());
    }

    @Test
    void unEnlaceYaUsadoSeRechaza() {
        TokenRecuperacion registro = new TokenRecuperacion(usuario, RecuperacionPasswordService.hash("tok"),
                AHORA.minusSeconds(60), AHORA.plusSeconds(600));
        registro.setUsadoEn(AHORA.minusSeconds(10));
        when(tokenRepository.findByTokenHash(RecuperacionPasswordService.hash("tok"))).thenReturn(Optional.of(registro));

        assertThrows(IllegalArgumentException.class, () -> service.restablecer("tok", "Nueva1234"));
    }

    @Test
    void unaContrasenaDebilSeRechazaSinConsumirElEnlace() {
        TokenRecuperacion registro = new TokenRecuperacion(usuario, RecuperacionPasswordService.hash("tok"),
                AHORA.minusSeconds(60), AHORA.plusSeconds(600));
        when(tokenRepository.findByTokenHash(RecuperacionPasswordService.hash("tok"))).thenReturn(Optional.of(registro));

        assertThrows(RuntimeException.class, () -> service.restablecer("tok", "corta"));
        assertEquals(null, registro.getUsadoEn());
    }

    @Test
    void unPedidoRepetidoEnPocosMinutosNoGeneraOtroEnlaceNiOtroMail() {
        TokenRecuperacion reciente = new TokenRecuperacion(usuario, "h", AHORA.minusSeconds(60), AHORA.plusSeconds(1700));
        when(usuarioRepository.findByUsername("enf1")).thenReturn(Optional.of(usuario));
        when(tokenRepository.findByUsuarioIdAndUsadoEnIsNull(4L)).thenReturn(List.of(reciente));

        service.solicitar("enf1");

        org.junit.jupiter.api.Assertions.assertNull(reciente.getUsadoEn());
        verify(tokenRepository, org.mockito.Mockito.never()).save(any());
        verify(mailService, org.mockito.Mockito.never()).enviarRecuperacion(any(), any());
    }

    @Test
    void elMailDeRecuperacionSeEnviaPorElEjecutorYNoDentroDelPedido() {
        java.util.List<Runnable> pendientes = new java.util.ArrayList<>();
        RecuperacionPasswordService conEjecutor = new RecuperacionPasswordService(usuarioRepository, tokenRepository,
                passwordEncoder, mailService, Clock.fixed(AHORA, ZoneOffset.UTC), pendientes::add);
        when(usuarioRepository.findByUsername("enf1")).thenReturn(Optional.of(usuario));

        conEjecutor.solicitar("enf1");

        verify(mailService, org.mockito.Mockito.never()).enviarRecuperacion(any(), any());
        assertEquals(1, pendientes.size());
        pendientes.get(0).run();
        verify(mailService).enviarRecuperacion(any(), any());
    }
}
