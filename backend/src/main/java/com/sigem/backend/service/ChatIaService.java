package com.sigem.backend.service;

import com.sigem.backend.dto.ChatIaPedidoDTO;
import com.sigem.backend.dto.ChatIaRespuestaDTO;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Asistente IA del Tablero gerencial (solo DIR). No guarda nada: cada pedido trae los últimos mensajes
 * de la conversación, que vive solo en el navegador.
 */
@Service
public class ChatIaService {

    private final Clock clock;

    public ChatIaService(Clock clock) {
        this.clock = clock;
    }

    // Por ahora una respuesta fija, hasta conectar el cliente de IA con herramientas (HT-06).
    public ChatIaRespuestaDTO responder(ChatIaPedidoDTO pedido) {
        ChatIaRespuestaDTO respuesta = ChatIaRespuestaDTO.texto(
                "El asistente todavía no está conectado a la IA. Pronto vas a poder pedirme informes del Tablero.");
        respuesta.setCalculadoEn(LocalDateTime.now(clock));
        return respuesta;
    }
}
