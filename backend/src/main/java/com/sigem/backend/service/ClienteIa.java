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
}
