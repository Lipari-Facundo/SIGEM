package com.sigem.backend.service;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.core.JsonValue;
import com.anthropic.core.RequestOptions;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.sigem.backend.exception.ServicioNoDisponibleException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** {@link ClienteIa} con el SDK oficial de Anthropic. Sin clave queda apagado y no crea el cliente. */
@Component
public class ClienteIaAnthropic implements ClienteIa {

    private static final Logger log = LoggerFactory.getLogger(ClienteIaAnthropic.class);
    // Incluye el razonamiento del modelo además del texto: con margen para que el resumen no se corte
    private static final long MAX_TOKENS = 8000L;
    /** Tope por vuelta del chat (incluye el razonamiento): evita respuestas desmedidas. No es un cupo de uso. */
    static final long MAX_TOKENS_CHAT = 6000L;
    /** Tiempo límite de cada vuelta del chat, por debajo del general del cliente. */
    static final Duration TIEMPO_LIMITE_CHAT = Duration.ofSeconds(30);
    /** Sin reintentos en el chat: el mensaje tiene un minuto en total y lo controla ChatIaService. */
    static final int REINTENTOS_CHAT = 0;

    private final String modelo;
    private final AnthropicClient cliente;
    private final AnthropicClient clienteChat;

    public ClienteIaAnthropic(
            @Value("${sigem.ia.api-key:}") String apiKey,
            @Value("${sigem.ia.modelo:claude-haiku-5-5}") String modelo) {
        this.modelo = modelo;
        this.cliente = apiKey == null || apiKey.isBlank()
                ? null
                : AnthropicOkHttpClient.builder()
                        .apiKey(apiKey.trim())
                        .timeout(Duration.ofSeconds(60))
                        .maxRetries(2)
                        .build();
        this.clienteChat = cliente == null ? null : cliente.withOptions(o -> o.maxRetries(REINTENTOS_CHAT));
    }

    @Override
    public boolean configurado() {
        return cliente != null;
    }

    @Override
    public String modelo() {
        return modelo;
    }

    @Override
    public String generar(String instrucciones, String contenido) {
        if (cliente == null) {
            throw new ServicioNoDisponibleException("La IA no está configurada en este servidor");
        }
        MessageCreateParams params = MessageCreateParams.builder()
                .model(modelo)
                .maxTokens(MAX_TOKENS)
                // Un resumen de datos ya calculados: poco razonamiento alcanza y sale más barato
                .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
                .system(instrucciones)
                .addUserMessage(contenido)
                .build();
        Message respuesta = llamar(() -> cliente.messages().create(params));
        if (respuesta.stopReason().filter(StopReason.REFUSAL::equals).isPresent()) {
            throw new ServicioNoDisponibleException("La IA no generó el resumen para estos datos");
        }
        if (respuesta.stopReason().filter(StopReason.MAX_TOKENS::equals).isPresent()) {
            throw new ServicioNoDisponibleException("El resumen salió incompleto. Probá de nuevo o con un período más corto");
        }
        String texto = respuesta.content().stream()
                .flatMap(bloque -> bloque.text().stream())
                .map(bloque -> bloque.text())
                .collect(Collectors.joining("\n"))
                .trim();
        if (texto.isEmpty()) {
            throw new ServicioNoDisponibleException("La IA no devolvió texto. Probá de nuevo");
        }
        return texto;
    }

    /** El menor entre el tope de una vuelta y lo que le queda al mensaje del chat. */
    static Duration plazoDeLaVuelta(Duration restante) {
        return restante == null || restante.compareTo(TIEMPO_LIMITE_CHAT) > 0 ? TIEMPO_LIMITE_CHAT : restante;
    }

    @Override
    public ConversacionIa.Respuesta conversar(String instrucciones, List<ConversacionIa.Mensaje> mensajes,
                                              List<ConversacionIa.Herramienta> herramientas, Duration plazo) {
        if (clienteChat == null) {
            throw new ServicioNoDisponibleException("La IA no está configurada en este servidor");
        }
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model(modelo)
                .maxTokens(MAX_TOKENS_CHAT)
                .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.MEDIUM).build())
                .system(instrucciones)
                .messages(mensajes.stream().map(ClienteIaAnthropic::aMensajeSdk).toList());
        herramientas.forEach(h -> params.addTool(aHerramientaSdk(h)));
        MessageCreateParams pedido = params.build();

        Message respuesta = llamar(() -> clienteChat.messages().create(pedido,
                RequestOptions.builder().timeout(plazoDeLaVuelta(plazo)).build()));

        List<ConversacionIa.Bloque> bloques = new ArrayList<>();
        for (ContentBlock bloque : respuesta.content()) {
            bloque.text().ifPresent(t -> bloques.add(new ConversacionIa.Texto(t.text())));
            bloque.toolUse().ifPresent(uso -> {
                Map<String, Object> entrada = new LinkedHashMap<>();
                Map<?, ?> crudo = uso._input().convert(Map.class);
                if (crudo != null) crudo.forEach((k, v) -> entrada.put(String.valueOf(k), v));
                bloques.add(new ConversacionIa.UsoHerramienta(uso.id(), uso.name(), entrada));
            });
        }
        ConversacionIa.MotivoFin motivo = respuesta.stopReason().map(ClienteIaAnthropic::motivo)
                .orElse(ConversacionIa.MotivoFin.OTRO);
        return new ConversacionIa.Respuesta(bloques, motivo,
                new ConversacionIa.Mensaje(ConversacionIa.ASISTENTE, bloques, respuesta.toParam()));
    }

    private static ConversacionIa.MotivoFin motivo(StopReason motivo) {
        if (StopReason.END_TURN.equals(motivo)) return ConversacionIa.MotivoFin.FIN;
        if (StopReason.TOOL_USE.equals(motivo)) return ConversacionIa.MotivoFin.HERRAMIENTA;
        if (StopReason.MAX_TOKENS.equals(motivo)) return ConversacionIa.MotivoFin.LIMITE_TOKENS;
        if (StopReason.REFUSAL.equals(motivo)) return ConversacionIa.MotivoFin.RECHAZO;
        return ConversacionIa.MotivoFin.OTRO;
    }

    private static MessageParam aMensajeSdk(ConversacionIa.Mensaje mensaje) {
        // Lo que devolvió el modelo en este mismo pedido se reenvía sin cambios (con su razonamiento).
        if (mensaje.nativo() instanceof MessageParam nativo) {
            return nativo;
        }
        List<ContentBlockParam> bloques = new ArrayList<>();
        for (ConversacionIa.Bloque bloque : mensaje.bloques()) {
            if (bloque instanceof ConversacionIa.Texto t) {
                bloques.add(ContentBlockParam.ofText(TextBlockParam.builder().text(t.texto()).build()));
            } else if (bloque instanceof ConversacionIa.ResultadoHerramienta r) {
                bloques.add(ContentBlockParam.ofToolResult(ToolResultBlockParam.builder()
                        .toolUseId(r.idUso())
                        .content(r.contenido())
                        .isError(r.error())
                        .build()));
            } else {
                throw new IllegalStateException("Un pedido de herramienta solo puede reenviarse tal como lo devolvió el modelo");
            }
        }
        return ConversacionIa.ASISTENTE.equals(mensaje.rol())
                ? MessageParam.ofAssistantOfContentBlockParams(bloques)
                : MessageParam.ofUserOfContentBlockParams(bloques);
    }

    private static Tool aHerramientaSdk(ConversacionIa.Herramienta herramienta) {
        Map<String, Object> esquema = herramienta.esquema();
        Tool.InputSchema.Builder entrada = Tool.InputSchema.builder()
                .properties(JsonValue.from(esquema.get("properties")));
        if (esquema.get("required") instanceof List<?> requeridos) {
            entrada.required(requeridos.stream().map(String::valueOf).toList());
        }
        return Tool.builder()
                .name(herramienta.nombre())
                .description(herramienta.descripcion())
                .inputSchema(entrada.build())
                .build();
    }

    /** Traduce los errores del proveedor a mensajes en español (503 vía ApiExceptionHandler). */
    private static Message llamar(Supplier<Message> llamada) {
        try {
            return llamada.get();
        } catch (UnauthorizedException e) {
            log.error("La clave de Anthropic fue rechazada (revisar SIGEM_ANTHROPIC_API_KEY)");
            throw new ServicioNoDisponibleException("La clave de IA del servidor no es válida");
        } catch (RateLimitException e) {
            throw new ServicioNoDisponibleException("La IA está recibiendo demasiados pedidos. Probá en un minuto");
        } catch (AnthropicServiceException e) {
            log.warn("Error de la API de Anthropic: {} {}", e.statusCode(), e.getMessage());
            throw new ServicioNoDisponibleException("La IA no está disponible en este momento. Probá más tarde");
        } catch (AnthropicException e) {
            if (esTiempoAgotado(e)) {
                throw new ServicioNoDisponibleException("La IA tardó demasiado en responder. Probá de nuevo o con una pregunta más concreta");
            }
            log.warn("No se pudo contactar a la API de Anthropic: {}", e.getMessage());
            throw new ServicioNoDisponibleException("No se pudo contactar al servicio de IA. Probá más tarde");
        }
    }

    private static boolean esTiempoAgotado(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof java.io.InterruptedIOException) return true;
        }
        return false;
    }
}
