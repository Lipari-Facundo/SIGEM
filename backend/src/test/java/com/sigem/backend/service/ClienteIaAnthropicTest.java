package com.sigem.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sigem.backend.exception.ServicioNoDisponibleException;
import org.junit.jupiter.api.Test;

class ClienteIaAnthropicTest {

    @Test
    void sinClaveQuedaApagadoYNoIntentaLlamarALaApi() {
        ClienteIaAnthropic cliente = new ClienteIaAnthropic("  ", "claude-haiku-5-5");

        assertFalse(cliente.configurado());
        assertEquals("claude-haiku-5-5", cliente.modelo());
        assertThrows(ServicioNoDisponibleException.class, () -> cliente.generar("instrucciones", "datos"));
    }
}
