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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Reglas de acceso por rol (SecurityConfig + @PreAuthorize). Solo verifica la autorización. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:permisos-por-rol;DB_CLOSE_DELAY=-1",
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
class PermisosPorRolTest {

    @MockBean(name = "initData")
    private CommandLineRunner initData;

    @Autowired
    private MockMvc mockMvc;

    private void prohibido(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    private void permitido(MockHttpServletRequestBuilder request) throws Exception {
        int estado = mockMvc.perform(request).andReturn().getResponse().getStatus();
        assertNotEquals(401, estado);
        assertNotEquals(403, estado);
    }

    @Test
    void sinSesionLaApiRespondeNoAutorizado() throws Exception {
        mockMvc.perform(get("/api/deposito-central/stock")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADM")
    void elAdministradorSoloConsultaElDepositoCentral() throws Exception {
        permitido(get("/api/deposito-central/stock"));
        prohibido(post("/api/deposito-central/stock"));
        prohibido(post("/api/deposito-central/stock/1/ingreso"));
        prohibido(put("/api/deposito-central/stock/1/minimo"));
        prohibido(post("/api/deposito-central/movimientos"));
        prohibido(put("/api/insumos/1"));
        prohibido(patch("/api/insumos/1/nombre"));
        prohibido(put("/api/insumos/1/archivar"));
    }

    @Test
    @WithMockUser(roles = "ADM")
    void elAdministradorSoloVeElDetalleDeLasReposiciones() throws Exception {
        permitido(get("/api/inventario/reposicion/historial"));
        prohibido(patch("/api/inventario/reposicion/1/archivar"));
        prohibido(post("/api/inventario/reposicion/1/entregas"));
        prohibido(put("/api/inventario/reposicion/1/rechazar"));
        prohibido(put("/api/inventario/reposicion/1"));
    }

    @Test
    @WithMockUser(roles = "ADM")
    void elAdministradorAuditaLasSolicitudesInternasSinCrearNiArchivar() throws Exception {
        permitido(get("/api/inventario/reposicion-interna/historial-completo"));
        prohibido(post("/api/inventario/reposicion-interna"));
        prohibido(patch("/api/inventario/reposicion-interna/1/toggle-archivo"));
        prohibido(put("/api/inventario/reposicion-interna/1"));
        prohibido(post("/api/inventario/reposicion-interna/1/reabastecer"));
    }

    @Test
    @WithMockUser(roles = "JEF")
    void elCoordinadorNoVeElHistorialCompletoDelAdministrador() throws Exception {
        prohibido(get("/api/inventario/reposicion-interna/historial-completo"));
    }

    @Test
    @WithMockUser(roles = "DES")
    void elDespachadorYaNoTieneAccesoAReposiciones() throws Exception {
        prohibido(get("/api/inventario/reposicion/historial"));
        prohibido(get("/api/inventario/reposicion/pendientes"));
    }

    @Test
    @WithMockUser(roles = "ENF")
    void elEnfermeroArchivaSusPedidosPeroNoLosDeOtros() throws Exception {
        prohibido(patch("/api/inventario/reposicion/1/archivar"));
        prohibido(get("/api/inventario/reposicion/historial"));
    }

    @Test
    @WithMockUser(roles = "DIR")
    void elDirectorVeElResumenDelTablero() throws Exception {
        permitido(get("/api/tablero/resumen"));
    }

    @Test
    @WithMockUser(roles = "DES")
    void elDespachadorNoVeElTableroGerencial() throws Exception {
        prohibido(get("/api/tablero/resumen"));
    }

    @Test
    @WithMockUser(roles = "JEF")
    void elCoordinadorVeElPanelDeEnfermeros() throws Exception {
        permitido(get("/api/guardias/panel-enfermeros"));
    }

    @Test
    @WithMockUser(roles = "ENF")
    void elEnfermeroNoVeElPanelDeEnfermeros() throws Exception {
        prohibido(get("/api/guardias/panel-enfermeros"));
    }

    @Test
    @WithMockUser(roles = "DES")
    void elDespachadorNoVeElPanelDeEnfermeros() throws Exception {
        prohibido(get("/api/guardias/panel-enfermeros"));
    }

    @Test
    @WithMockUser(roles = "ENF")
    void soloElDespachadorEditaIncidentes() throws Exception {
        prohibido(put("/api/incidentes/1"));
    }
}
