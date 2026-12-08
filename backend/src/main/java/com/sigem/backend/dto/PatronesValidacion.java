package com.sigem.backend.dto;

/**
 * Expresiones regulares comunes para {@code @Pattern} en los DTO de entrada.
 * Las mismas reglas están en el frontend ({@code utils/validaciones.js}).
 * Todas aceptan el texto vacío: la obligatoriedad la marca {@code @NotBlank}.
 */
public final class PatronesValidacion {

    // Se toleran espacios alrededor: el frontend recorta antes de validar y no siempre antes de enviar.

    /** Nombres y apellidos: empieza con letra; solo letras (con tildes), espacios, punto, apóstrofo y guion. */
    public static final String NOMBRE_PERSONA = "^\\s*$|^\\s*\\p{L}[\\p{L} .'-]*$";

    /** Texto libre que no puede ser solo números o símbolos: tiene que incluir al menos una letra. */
    public static final String CON_LETRAS = "^\\s*$|(?s).*\\p{L}.*";

    /** Número de serie: letras, números, espacio, punto, barra, guion y guion bajo; empieza con letra o número. */
    public static final String NUMERO_SERIE = "^\\s*$|^\\s*[A-Za-z0-9][A-Za-z0-9 ./_-]*$";
    public static final String MENSAJE_NUMERO_SERIE = "El número de serie solo puede tener letras, números, espacios, punto, barra o guiones";

    private PatronesValidacion() {
    }
}
