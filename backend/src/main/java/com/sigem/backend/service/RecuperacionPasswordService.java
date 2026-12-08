package com.sigem.backend.service;

import com.sigem.backend.model.TokenRecuperacion;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.TokenRecuperacionRepository;
import com.sigem.backend.repository.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Recuperación de contraseña por enlace con vencimiento. La contraseña actual sigue valiendo
 * hasta que se usa el enlace, así nadie puede bloquearle la cuenta a otro pidiendo un reseteo.
 */
@Service
public class RecuperacionPasswordService {

    static final Duration VIGENCIA = Duration.ofMinutes(30);
    /** Misma respuesta exista o no el usuario: no revela qué cuentas existen. */
    public static final String MENSAJE_SOLICITUD =
            "Si el usuario o email existe y está activo, te enviamos un enlace para restablecer la contraseña. Vence en 30 minutos.";
    static final String ENLACE_INVALIDO = "El enlace no es válido o ya venció. Pedí uno nuevo desde el inicio de sesión.";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UsuarioRepository usuarioRepository;
    private final TokenRecuperacionRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final MailService mailService;
    private final Clock clock;

    public RecuperacionPasswordService(UsuarioRepository usuarioRepository,
                                       TokenRecuperacionRepository tokenRepository,
                                       PasswordEncoder passwordEncoder,
                                       MailService mailService,
                                       Clock clock) {
        this.usuarioRepository = usuarioRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
        this.clock = clock;
    }

    @Transactional
    public void solicitar(String usuarioOEmail) {
        String valor = usuarioOEmail == null ? "" : usuarioOEmail.trim();
        if (valor.isEmpty()) {
            return;
        }
        Optional<Usuario> encontrado = usuarioRepository.findByUsername(valor)
                .or(() -> usuarioRepository.findByEmail(valor));
        if (encontrado.isEmpty() || !encontrado.get().isActivo()
                || encontrado.get().getEmail() == null || encontrado.get().getEmail().isBlank()) {
            return;
        }
        Usuario usuario = encontrado.get();
        Instant ahora = clock.instant();
        // Un solo enlace vigente por usuario: los anteriores quedan anulados.
        tokenRepository.findByUsuarioIdAndUsadoEnIsNull(usuario.getId())
                .forEach(anterior -> anterior.setUsadoEn(ahora));

        String token = generarToken();
        tokenRepository.save(new TokenRecuperacion(usuario, hash(token), ahora, ahora.plus(VIGENCIA)));
        mailService.enviarRecuperacion(usuario, token);
    }

    @Transactional
    public void restablecer(String token, String passwordNueva) {
        Instant ahora = clock.instant();
        TokenRecuperacion registro = tokenRepository.findByTokenHash(hash(token == null ? "" : token.trim()))
                .filter(t -> t.esValido(ahora))
                .orElseThrow(() -> new IllegalArgumentException(ENLACE_INVALIDO));
        Usuario usuario = registro.getUsuario();
        if (!usuario.isActivo()) {
            throw new IllegalArgumentException(ENLACE_INVALIDO);
        }
        UsuarioService.validarPassword(passwordNueva);

        usuario.setPassword(passwordEncoder.encode(passwordNueva));
        usuario.setDebeCambiarPassword(false);
        usuario.setIntentosFallidos(0);
        usuario.setBloqueadoHasta(null);
        usuarioRepository.save(usuario);
        registro.setUsadoEn(ahora);
        tokenRepository.save(registro);
    }

    static String generarToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
