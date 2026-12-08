package com.sigem.backend.controller;

import com.sigem.backend.H2TestDataSourceGuard;
import com.sigem.backend.model.Rol;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.UsuarioRepository;
import com.sigem.backend.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Primer ingreso con contraseña temporal: solo se puede cambiar la contraseña hasta hacerlo. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:primer-ingreso;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "sigem.jwt.secret-base64=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
        "spring.sql.init.mode=never",
        "spring.flyway.enabled=false",
        "sigem.tareas-programadas.habilitadas=false"
})
@AutoConfigureMockMvc
@Import(H2TestDataSourceGuard.class)
class PrimerIngresoApiTest {

    @MockBean(name = "initData")
    private CommandLineRunner initData;

    @Autowired private MockMvc mockMvc;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtUtil jwtUtil;

    private String token;

    @BeforeEach
    void setUp() {
        usuarioRepository.findByUsername("nora").ifPresent(usuarioRepository::delete);
        Usuario usuario = new Usuario();
        usuario.setUsername("nora");
        usuario.setPassword(passwordEncoder.encode("Temporal1abc"));
        usuario.setNombre("Nora");
        usuario.setApellido("Sosa");
        usuario.setDni("30999888");
        usuario.setEmail("nora@sigem.test");
        usuario.setRol(Rol.ENF);
        usuario.setActivo(true);
        usuario.setDebeCambiarPassword(true);
        token = jwtUtil.generateToken(usuarioRepository.save(usuario));
    }

    @Test
    void elLoginAvisaQueDebeCambiarLaContrasena() throws Exception {
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nora\",\"password\":\"Temporal1abc\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.debeCambiarPassword").value(true));
    }

    @Test
    void conLaContrasenaTemporalElRestoDeLaApiRespondeProhibido() throws Exception {
        mockMvc.perform(get("/api/usuarios/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("contraseña temporal")));
    }

    @Test
    void despuesDeCambiarlaPuedeUsarElSistema() throws Exception {
        mockMvc.perform(post("/api/auth/cambiar-password").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"passwordActual\":\"Temporal1abc\",\"passwordNueva\":\"MiClave2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.debeCambiarPassword").value(false));

        mockMvc.perform(get("/api/usuarios/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void sinSesionNoSePuedeCambiarLaContrasena() throws Exception {
        mockMvc.perform(post("/api/auth/cambiar-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"passwordActual\":\"Temporal1abc\",\"passwordNueva\":\"MiClave2026\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void recuperarContrasenaEsPublicoYRespondeIgualAunqueElUsuarioNoExista() throws Exception {
        mockMvc.perform(post("/api/auth/recuperar-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuarioOEmail\":\"no-existe\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(
                        com.sigem.backend.service.RecuperacionPasswordService.MENSAJE_SOLICITUD));
    }

    @Test
    void restablecerConUnEnlaceInventadoDevuelveSolicitudInvalida() throws Exception {
        mockMvc.perform(post("/api/auth/restablecer-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"inventado\",\"passwordNueva\":\"Nueva1234\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void recuperarContrasenaEsPublicoYRespondeIgualAunqueElUsuarioNoExista() throws Exception {
        mockMvc.perform(post("/api/auth/recuperar-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"usuarioOEmail\":\"no-existe\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(
                        com.sigem.backend.service.RecuperacionPasswordService.MENSAJE_SOLICITUD));
    }

    @Test
    void restablecerConUnEnlaceInventadoDevuelveSolicitudInvalida() throws Exception {
        mockMvc.perform(post("/api/auth/restablecer-password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"inventado\",\"passwordNueva\":\"Nueva1234\"}"))
                .andExpect(status().isBadRequest());
    }
}
