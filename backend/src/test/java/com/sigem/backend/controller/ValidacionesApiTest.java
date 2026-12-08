package com.sigem.backend.controller;

import com.sigem.backend.H2TestDataSourceGuard;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Validaciones por campo (Bean Validation): datos inválidos devuelven 400 con un mensaje en español. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:validaciones-api;DB_CLOSE_DELAY=-1",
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
class ValidacionesApiTest {

    @MockBean(name = "initData")
    private CommandLineRunner initData;

    @Autowired
    private MockMvc mockMvc;

    private void rechazado(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                           String json, String mensaje) throws Exception {
        mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(mensaje));
    }

    @Test
    void elLoginSinUsuarioPideCompletarlo() throws Exception {
        rechazado(post("/api/auth/login"), "{\"username\":\"\",\"password\":\"x\"}", "Ingresá el usuario");
    }

    @Test
    @WithMockUser(roles = "ADM")
    void unMovilConPatenteInvalidaSeRechaza() throws Exception {
        rechazado(post("/api/moviles"), "{\"patente\":\"12-XYZ\"}", "La patente debe tener el formato AA123BB o ABC123");
    }

    @Test
    @WithMockUser(roles = "ADM")
    void unUsuarioConDniConPuntosSeRechaza() throws Exception {
        rechazado(post("/api/usuarios"), "{\"dni\":\"30.123.456\"}", "El DNI debe tener 7 u 8 números, sin puntos");
    }

    @Test
    @WithMockUser(roles = "JEF")
    void unMovimientoDeDepositoConCantidadNegativaSeRechaza() throws Exception {
        rechazado(post("/api/deposito-central/movimientos"),
                "{\"insumoId\":1,\"tipo\":\"INGRESO\",\"cantidad\":-3,\"motivo\":\"x\"}",
                "La cantidad debe ser mayor a cero");
    }

    @Test
    @WithMockUser(roles = "DES")
    void unIncidenteConDniDePacienteInvalidoSeRechaza() throws Exception {
        rechazado(post("/api/incidentes"),
                "{\"ubicacion\":\"Calle 1\",\"motivo\":\"Caída\",\"prioridad\":\"ALTA\",\"pacienteDni\":\"abc\"}",
                "El DNI del paciente debe tener 7 u 8 números, sin puntos");
    }
}
