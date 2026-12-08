package com.sigem.backend.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PatronesValidacionTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void crearValidador() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void cerrarValidador() {
        factory.close();
    }

    private static UsuarioDTO usuario(String nombre, String apellido) {
        UsuarioDTO dto = new UsuarioDTO();
        dto.setNombre(nombre);
        dto.setApellido(apellido);
        dto.setDni("30111222");
        return dto;
    }

    private static Set<String> camposConError(Object dto) {
        Set<ConstraintViolation<Object>> errores = validator.validate(dto);
        return errores.stream().map(e -> e.getPropertyPath().toString()).collect(Collectors.toSet());
    }

    @Test
    void nombreYApellidoAceptanLetrasConTildesEspaciosApostrofoYGuion() {
        assertEquals(Set.of(), camposConError(usuario("María José", "O'Connor-Núñez")));
    }

    @Test
    void toleranEspaciosAlrededorComoElFrontend() {
        assertEquals(Set.of(), camposConError(usuario(" María", "Pérez ")));
        IncidenteCreateDTO dto = new IncidenteCreateDTO();
        dto.setDescripcion(" ");
        assertTrue(camposConError(dto).stream().noneMatch("descripcion"::equals));
    }

    @Test
    void nombreYApellidoRechazanNumerosYSimbolos() {
        assertEquals(Set.of("nombre", "apellido"), camposConError(usuario("12345", "Pérez2")));
    }

    @Test
    void textoLibreDelIncidenteRechazaSoloNumerosPeroAceptaDireccionesConNumero() {
        IncidenteCreateDTO dto = new IncidenteCreateDTO();
        dto.setUbicacion("Mitre 900");
        dto.setMotivo("123");
        dto.setPacienteNombre("Ana Gómez");
        assertEquals(Set.of("motivo"), camposConError(dto).stream()
                .filter(c -> Set.of("ubicacion", "motivo", "pacienteNombre").contains(c))
                .collect(Collectors.toSet()));
    }

    @Test
    void numeroDeSerieAceptaFormatosRealesYRechazaSimbolosRaros() {
        EquipoMedicoCreateDTO valido = new EquipoMedicoCreateDTO("OXIMETRO", "DEMO-EQM-M1/2024.A", "Mindray", "PM-60");
        EquipoMedicoCreateDTO invalido = new EquipoMedicoCreateDTO("OXIMETRO", "#$%", "1234", "PM-60");
        assertTrue(camposConError(valido).isEmpty());
        assertEquals(Set.of("numeroSerie", "marca"), camposConError(invalido));
    }
}
