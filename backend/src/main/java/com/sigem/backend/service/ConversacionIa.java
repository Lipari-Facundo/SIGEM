package com.sigem.backend.service;

import java.util.List;
import java.util.Map;

/**
 * Tipos de una conversación con herramientas, independientes del proveedor de IA. Así
 * {@link ChatIaService} y sus tests no dependen del SDK.
 */
public final class ConversacionIa {

    private ConversacionIa() {
    }

    public static final String USUARIO = "user";
    public static final String ASISTENTE = "assistant";

    /** Un bloque de un mensaje: texto, un pedido de herramienta del modelo o el resultado que le devolvemos. */
    public sealed interface Bloque permits Texto, UsoHerramienta, ResultadoHerramienta {
    }

    public record Texto(String texto) implements Bloque {
    }

    /** El modelo pide ejecutar una herramienta. {@code entrada} es el JSON ya convertido a mapas y listas. */
    public record UsoHerramienta(String id, String nombre, Map<String, Object> entrada) implements Bloque {
    }

    public record ResultadoHerramienta(String idUso, String contenido, boolean error) implements Bloque {
    }

    /**
     * Un mensaje de la conversación. {@code nativo} guarda, si existe, el mensaje tal como lo devolvió el
     * proveedor (con su razonamiento interno), para reenviarlo sin cambios dentro del mismo pedido.
     */
    public record Mensaje(String rol, List<Bloque> bloques, Object nativo) {
        public static Mensaje usuario(String texto) {
            return new Mensaje(USUARIO, List.of(new Texto(texto)), null);
        }

        public static Mensaje asistente(String texto) {
            return new Mensaje(ASISTENTE, List.of(new Texto(texto)), null);
        }
    }

    /** Una herramienta que el modelo puede pedir. {@code esquema} es el JSON Schema de su entrada. */
    public record Herramienta(String nombre, String descripcion, Map<String, Object> esquema) {
    }

    public enum MotivoFin { FIN, HERRAMIENTA, LIMITE_TOKENS, RECHAZO, OTRO }

    /** Respuesta del modelo: sus bloques, el motivo de fin y el mensaje para reenviarlo en la próxima vuelta. */
    public record Respuesta(List<Bloque> bloques, MotivoFin motivoFin, Mensaje comoMensaje) {

        public String texto() {
            StringBuilder texto = new StringBuilder();
            for (Bloque bloque : bloques) {
                if (bloque instanceof Texto t && t.texto() != null) {
                    if (!texto.isEmpty()) texto.append('\n');
                    texto.append(t.texto());
                }
            }
            return texto.toString().trim();
        }

        public List<UsoHerramienta> usos() {
            return bloques.stream()
                    .filter(UsoHerramienta.class::isInstance)
                    .map(UsoHerramienta.class::cast)
                    .toList();
        }
    }
}
