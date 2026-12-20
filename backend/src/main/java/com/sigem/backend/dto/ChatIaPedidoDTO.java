package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * Pedido al Asistente IA del Tablero gerencial. El navegador manda los últimos mensajes de la
 * conversación (el servidor no guarda nada) y el filtro de fechas activo del Tablero.
 */
public class ChatIaPedidoDTO {

    public static final int MAX_MENSAJES = 10;

    @NotEmpty(message = "La conversación no tiene mensajes")
    @Size(max = MAX_MENSAJES, message = "Se envían como máximo los últimos 10 mensajes")
    @Valid
    private List<MensajeChatIaDTO> mensajes;

    /** Filtro de fechas activo del Tablero: se usa cuando la pregunta no indica un período. */
    private LocalDate desde;
    private LocalDate hasta;

    public List<MensajeChatIaDTO> getMensajes() { return mensajes; }
    public void setMensajes(List<MensajeChatIaDTO> mensajes) { this.mensajes = mensajes; }

    public LocalDate getDesde() { return desde; }
    public void setDesde(LocalDate desde) { this.desde = desde; }

    public LocalDate getHasta() { return hasta; }
    public void setHasta(LocalDate hasta) { this.hasta = hasta; }
}
