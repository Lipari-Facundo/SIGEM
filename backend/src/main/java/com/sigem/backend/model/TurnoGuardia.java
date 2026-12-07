package com.sigem.backend.model;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Optional;

/**
 * Catálogo de turnos de guardia. El código ("7-19") es lo que se guarda en
 * {@code guardias.turno}; los horarios se interpretan en la zona horaria del negocio.
 */
public enum TurnoGuardia {

    T_7_19("7-19", "Turno 7:00 - 19:00", 7, 12),
    T_8_20("8-20", "Turno 8:00 - 20:00", 8, 12),
    T_19_7("19-7", "Turno 19:00 - 7:00 (noche)", 19, 12),
    T_20_8("20-8", "Turno 20:00 - 8:00 (noche)", 20, 12),
    T_7_7("7-7", "Turno 7:00 - 7:00 (guardia completa)", 7, 24),
    T_8_8("8-8", "Turno 8:00 - 8:00 (guardia completa)", 8, 24);

    /** Cuánto antes del horario de inicio se permite iniciar la guardia. */
    public static final Duration TOLERANCIA_INICIO = Duration.ofMinutes(60);

    private final String codigo;
    private final String etiqueta;
    private final int horaInicio;
    private final int duracionHoras;

    TurnoGuardia(String codigo, String etiqueta, int horaInicio, int duracionHoras) {
        this.codigo = codigo;
        this.etiqueta = etiqueta;
        this.horaInicio = horaInicio;
        this.duracionHoras = duracionHoras;
    }

    public String getCodigo() { return codigo; }
    public String getEtiqueta() { return etiqueta; }
    public int getHoraInicio() { return horaInicio; }
    public int getDuracionHoras() { return duracionHoras; }

    public static Optional<TurnoGuardia> desdeCodigo(String codigo) {
        if (codigo == null) return Optional.empty();
        String limpio = codigo.trim();
        return Arrays.stream(values()).filter(t -> t.codigo.equals(limpio)).findFirst();
    }

    /** Horario concreto de un turno: inicio y fin en la zona del negocio. */
    public record Ventana(ZonedDateTime inicio, ZonedDateTime fin) { }

    /**
     * Turno que se puede iniciar en este momento: el que ya empezó y no terminó, o el que
     * empieza dentro de la tolerancia. Si hay dos posibles, se elige el que empieza más tarde.
     */
    public Optional<Ventana> ventanaVigente(ZonedDateTime ahora) {
        LocalDate hoy = ahora.toLocalDate();
        for (int dias = 1; dias >= -1; dias--) {
            ZonedDateTime inicio = hoy.plusDays(dias).atTime(horaInicio, 0).atZone(ahora.getZone());
            ZonedDateTime fin = inicio.plusHours(duracionHoras);
            if (!ahora.isBefore(inicio.minus(TOLERANCIA_INICIO)) && ahora.isBefore(fin)) {
                return Optional.of(new Ventana(inicio, fin));
            }
        }
        return Optional.empty();
    }

    /** Próximo momento (después de ahora) en que se puede iniciar este turno. */
    public ZonedDateTime proximoInicioPermitido(ZonedDateTime ahora) {
        ZonedDateTime inicio = ahora.toLocalDate().atTime(horaInicio, 0).atZone(ahora.getZone());
        while (!inicio.minus(TOLERANCIA_INICIO).isAfter(ahora)) {
            inicio = inicio.plusDays(1);
        }
        return inicio.minus(TOLERANCIA_INICIO);
    }
}
