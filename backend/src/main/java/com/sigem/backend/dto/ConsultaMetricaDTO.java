package com.sigem.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Una consulta al catálogo de métricas del Asistente IA (qué métrica, cómo agrupar, filtros y
 * período). El catálogo la valida antes de calcular. En las respuestas también lleva el nombre en
 * español de la métrica, para el detalle "de dónde salen los datos".
 */
public class ConsultaMetricaDTO {

    @NotBlank(message = "Falta indicar la métrica")
    @Size(max = 60, message = "Métrica inválida")
    private String metrica;

    private String nombre;

    @Size(max = 2, message = "Se puede agrupar por hasta 2 dimensiones")
    private List<String> agruparPor;

    @Size(max = 4, message = "Se pueden aplicar hasta 4 filtros")
    private Map<String, String> filtros;

    private LocalDate desde;
    private LocalDate hasta;

    public String getMetrica() { return metrica; }
    public void setMetrica(String metrica) { this.metrica = metrica; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public List<String> getAgruparPor() { return agruparPor; }
    public void setAgruparPor(List<String> agruparPor) { this.agruparPor = agruparPor; }

    public Map<String, String> getFiltros() { return filtros; }
    public void setFiltros(Map<String, String> filtros) { this.filtros = filtros; }

    public LocalDate getDesde() { return desde; }
    public void setDesde(LocalDate desde) { this.desde = desde; }

    public LocalDate getHasta() { return hasta; }
    public void setHasta(LocalDate hasta) { this.hasta = hasta; }
}
