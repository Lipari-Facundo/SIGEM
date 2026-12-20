package com.sigem.backend.service;

/** Generación de texto con IA. Separado del SDK para poder probar los servicios sin llamar a la API. */
public interface ClienteIa {

    /** true si hay clave cargada (SIGEM_ANTHROPIC_API_KEY). */
    boolean configurado();

    /** Nombre del modelo que se usa, para mostrarlo junto al texto generado. */
    String modelo();

    /**
     * Devuelve el texto que responde el modelo.
     *
     * @throws com.sigem.backend.exception.ServicioNoDisponibleException si no está configurado, falla o no responde
     */
    String generar(String instrucciones, String contenido);

    /**
     * Una vuelta de conversación con herramientas (tool use): manda las instrucciones del sistema, los
     * mensajes y las herramientas disponibles, y devuelve la respuesta del modelo (texto y/o pedidos de
     * herramienta). El bucle lo maneja quien llama. {@code plazo}: tiempo que le queda al mensaje del
     * chat; la vuelta no puede pasarse de él.
     *
     * @throws com.sigem.backend.exception.ServicioNoDisponibleException si no está configurado, falla o no responde
     */
    ConversacionIa.Respuesta conversar(String instrucciones, java.util.List<ConversacionIa.Mensaje> mensajes,
                                       java.util.List<ConversacionIa.Herramienta> herramientas,
                                       java.time.Duration plazo);
}
