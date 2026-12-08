package com.sigem.backend.controller;

import jakarta.validation.Valid;
import com.sigem.backend.dto.CambioPasswordDTO;
import com.sigem.backend.dto.LoginRequestDTO;
import com.sigem.backend.dto.LoginResponseDTO;
import com.sigem.backend.dto.RecuperacionPasswordDTO;
import com.sigem.backend.dto.RestablecerPasswordDTO;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.service.AuthService;
import com.sigem.backend.service.RecuperacionPasswordService;
import com.sigem.backend.service.UsuarioService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final UsuarioService usuarioService;
    private final RecuperacionPasswordService recuperacionPasswordService;

    public AuthController(AuthService authService, UsuarioService usuarioService,
                          RecuperacionPasswordService recuperacionPasswordService) {
        this.authService = authService;
        this.usuarioService = usuarioService;
        this.recuperacionPasswordService = recuperacionPasswordService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDTO> login(@Valid @RequestBody LoginRequestDTO request) {
        return ResponseEntity.ok(authService.login(request));
    }

    // Recuperación de contraseña (pública): siempre responde lo mismo, exista o no el usuario.
    @PostMapping("/recuperar-password")
    public ResponseEntity<Map<String, Object>> recuperarPassword(@Valid @RequestBody RecuperacionPasswordDTO dto) {
        recuperacionPasswordService.solicitar(dto.getUsuarioOEmail());
        return ResponseEntity.ok(Map.of("message", RecuperacionPasswordService.MENSAJE_SOLICITUD));
    }

    @PostMapping("/restablecer-password")
    public ResponseEntity<Map<String, Object>> restablecerPassword(@Valid @RequestBody RestablecerPasswordDTO dto) {
        recuperacionPasswordService.restablecer(dto.getToken(), dto.getPasswordNueva());
        return ResponseEntity.ok(Map.of("message", "Listo: ya podés ingresar con tu contraseña nueva."));
    }

    // Cambio de contraseña propio; obligatorio en el primer ingreso con contraseña temporal
    @PostMapping("/cambiar-password")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Map<String, Object>> cambiarPassword(@Valid @RequestBody CambioPasswordDTO dto,
                                                               Authentication authentication) {
        Usuario actual = usuarioService.obtenerUsuarioActual(authentication);
        Usuario actualizado = usuarioService.cambiarPassword(actual.getId(), dto.getPasswordActual(), dto.getPasswordNueva());
        return ResponseEntity.ok(Map.of(
                "message", "Contraseña actualizada",
                "debeCambiarPassword", actualizado.isDebeCambiarPassword()));
    }
}
