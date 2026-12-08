package com.sigem.backend.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class UsuarioResumidoJsonTest {

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void elUsuarioAsignadoAUnIncidenteNoExponeDatosPersonales() throws Exception {
        Usuario enfermero = new Usuario();
        enfermero.setId(7L);
        enfermero.setUsername("jperez");
        enfermero.setRol(Rol.ENF);
        enfermero.setNombre("Juan");
        enfermero.setApellido("Pérez");
        enfermero.setDni("30111222");
        enfermero.setEmail("jperez@sigem.com");
        enfermero.setDomicilio("Mitre 900");
        Incidente incidente = new Incidente();
        incidente.setAsignadoA(enfermero);

        JsonNode asignado = mapper.readTree(mapper.writeValueAsString(incidente)).get("asignadoA");

        assertEquals("Juan", asignado.get("nombre").asText());
        assertEquals("Pérez", asignado.get("apellido").asText());
        for (String campo : new String[] { "id", "username", "rol" }) {
            assertTrue(asignado.has(campo), "Debería exponer " + campo);
        }
        for (String campo : new String[] { "dni", "email", "domicilio", "telefono", "fechaNacimiento", "password", "intentosFallidos" }) {
            assertFalse(asignado.has(campo), "No debería exponer " + campo);
        }
    }
}
