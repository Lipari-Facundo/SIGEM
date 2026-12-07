package com.sigem.backend.controller;

import jakarta.validation.Valid;
import com.sigem.backend.dto.CambioPasswordDTO;
import com.sigem.backend.dto.LoginRequestDTO;
import com.sigem.backend.dto.LoginResponseDTO;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.service.AuthService;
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

    public AuthController(AuthService authService, UsuarioService usuarioService) {
        this.authService = authService;
        this.usuarioService = usuarioService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDTO> login(@Valid @RequestBody LoginRequestDTO request) {
        return ResponseEntity.ok(authService.login(request));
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
