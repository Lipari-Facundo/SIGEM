package com.sigem.backend.service;

import com.sigem.backend.dto.LoginRequestDTO;
import com.sigem.backend.dto.LoginResponseDTO;
import com.sigem.backend.exception.CredencialesInvalidasException;
import com.sigem.backend.exception.CuentaBloqueadaException;
import com.sigem.backend.exception.CuentaInactivaException;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.UsuarioRepository;
import com.sigem.backend.security.JwtUtil;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
public class AuthService {

    static final int MAX_INTENTOS = 5;
    static final Duration DURACION_BLOQUEO = Duration.ofMinutes(15);

    private final AuthenticationManager authenticationManager;
    private final UsuarioRepository usuarioRepository;
    private final JwtUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public AuthService(AuthenticationManager authenticationManager,
                       UsuarioRepository usuarioRepository,
                       JwtUtil jwtUtil,
                       PasswordEncoder passwordEncoder,
                       Clock clock) {
        this.authenticationManager = authenticationManager;
        this.usuarioRepository = usuarioRepository;
        this.jwtUtil = jwtUtil;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    // Sin @Transactional a propósito: el contador de intentos se guarda aunque el login lance excepción.
    public LoginResponseDTO login(LoginRequestDTO request) {
        Instant ahora = clock.instant();
        Usuario usuario = usuarioRepository.findByUsername(request.getUsername()).orElse(null);

        if (usuario != null && usuario.estaBloqueado(ahora)) {
            throw new CuentaBloqueadaException(minutosRestantes(usuario, ahora));
        }

        // Usuario dado de baja: solo se le avisa si la contraseña es correcta (no revela qué usuarios existen).
        if (usuario != null && !usuario.isActivo() && usuario.getPassword() != null
                && passwordEncoder.matches(request.getPassword(), usuario.getPassword())) {
            throw new CuentaInactivaException();
        }

        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword()));
        } catch (AuthenticationException e) {
            registrarIntentoFallido(usuario, ahora);
            throw new CredencialesInvalidasException();
        }

        if (usuario == null) {
            throw new CredencialesInvalidasException();
        }
        if (usuario.getIntentosFallidos() > 0 || usuario.getBloqueadoHasta() != null) {
            usuario.setIntentosFallidos(0);
            usuario.setBloqueadoHasta(null);
            usuarioRepository.save(usuario);
        }

        LoginResponseDTO respuesta = new LoginResponseDTO(
                jwtUtil.generateToken(usuario),
                usuario.getUsername(),
                usuario.getRol().name(),
                usuario.getNombre(),
                usuario.getApellido(),
                usuario.isActivo(),
                usuario.getFotoPerfil()
        );
        respuesta.setDebeCambiarPassword(usuario.isDebeCambiarPassword());
        return respuesta;
    }

    private void registrarIntentoFallido(Usuario usuario, Instant ahora) {
        // Los inexistentes no acumulan intentos. Los desactivados sí: si no, el aviso de "inactivo"
        // (que solo sale con la contraseña correcta) permitiría adivinarla sin límite.
        if (usuario == null) {
            return;
        }
        int intentos = usuario.getIntentosFallidos() + 1;
        if (intentos >= MAX_INTENTOS) {
            usuario.setIntentosFallidos(0);
            usuario.setBloqueadoHasta(ahora.plus(DURACION_BLOQUEO));
            usuarioRepository.save(usuario);
            throw new CuentaBloqueadaException(DURACION_BLOQUEO.toMinutes());
        }
        usuario.setIntentosFallidos(intentos);
        usuarioRepository.save(usuario);
    }

    private long minutosRestantes(Usuario usuario, Instant ahora) {
        long segundos = Duration.between(ahora, usuario.getBloqueadoHasta()).getSeconds();
        return Math.max(1, (segundos + 59) / 60);
    }
}
