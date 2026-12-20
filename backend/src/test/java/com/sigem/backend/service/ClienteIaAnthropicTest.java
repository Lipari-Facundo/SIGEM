package com.sigem.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sigem.backend.exception.ServicioNoDisponibleException;
import java.util.List;
import org.junit.jupiter.api.Test;

class ClienteIaAnthropicTest {

    @Test
    void sinClaveQuedaApagadoYNoIntentaLlamarALaApi() {
        ClienteIaAnthropic cliente = new ClienteIaAnthropic("  ", "claude-haiku-5-5");

        assertFalse(cliente.configurado());
        assertEquals("claude-haiku-5-5", cliente.modelo());
        assertThrows(ServicioNoDisponibleException.class, () -> cliente.generar("instrucciones", "datos"));
    }

    @Test
    void sinClaveElChatTambienQuedaApagadoConUnMensajeEnEspanol() {
        ClienteIaAnthropic cliente = new ClienteIaAnthropic("", "claude-haiku-5-5");

        ServicioNoDisponibleException error = assertThrows(ServicioNoDisponibleException.class,
                () -> cliente.conversar("instrucciones", List.of(ConversacionIa.Mensaje.usuario("Hola")), List.of(), java.time.Duration.ofSeconds(60)));
        assertEquals("La IA no está configurada en este servidor", error.getMessage());
    }

    @Test
    void elChatTieneTopeDeTokensYTiempoLimitePorVuelta() {
        assertEquals(6000L, ClienteIaAnthropic.MAX_TOKENS_CHAT);
        assertEquals(30, ClienteIaAnthropic.TIEMPO_LIMITE_CHAT.toSeconds());
    }

    @Test
    void cadaVueltaDelChatUsaElMenorEntreSuTopeYElTiempoQueQuedaSinReintentos() {
        assertEquals(java.time.Duration.ofSeconds(30), ClienteIaAnthropic.plazoDeLaVuelta(java.time.Duration.ofSeconds(60)));
        assertEquals(java.time.Duration.ofSeconds(12), ClienteIaAnthropic.plazoDeLaVuelta(java.time.Duration.ofSeconds(12)));
        // Un reintento después de un timeout podría pasarse del minuto que tiene cada mensaje del chat.
        assertEquals(0, ClienteIaAnthropic.REINTENTOS_CHAT);
    }
}
