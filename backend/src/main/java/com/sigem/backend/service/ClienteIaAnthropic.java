package com.sigem.backend.service;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.sigem.backend.exception.ServicioNoDisponibleException;
import java.time.Duration;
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

    private final String modelo;
    private final AnthropicClient cliente;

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
        try {
            Message respuesta = cliente.messages().create(params);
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
        } catch (UnauthorizedException e) {
            log.error("La clave de Anthropic fue rechazada (revisar SIGEM_ANTHROPIC_API_KEY)");
            throw new ServicioNoDisponibleException("La clave de IA del servidor no es válida");
        } catch (RateLimitException e) {
            throw new ServicioNoDisponibleException("La IA está recibiendo demasiados pedidos. Probá en un minuto");
        } catch (AnthropicServiceException e) {
            log.warn("Error de la API de Anthropic: {} {}", e.statusCode(), e.getMessage());
            throw new ServicioNoDisponibleException("La IA no está disponible en este momento. Probá más tarde");
        } catch (AnthropicException e) {
            log.warn("No se pudo contactar a la API de Anthropic: {}", e.getMessage());
            throw new ServicioNoDisponibleException("No se pudo contactar al servicio de IA. Probá más tarde");
        }
    }
}
