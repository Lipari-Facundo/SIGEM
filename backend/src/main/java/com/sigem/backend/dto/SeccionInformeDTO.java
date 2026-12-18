package com.sigem.backend.dto;

import java.util.List;

/**
 * Una tabla del informe. Las celdas son números, o el texto "menos de 3" en los grupos chicos.
 * {@code totales} es la fila de totales (null si no corresponde).
 */
public class SeccionInformeDTO {

    private String titulo;
    private List<String> columnas;
    private List<List<Object>> filas;
    private List<Object> totales;

    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }

    public List<String> getColumnas() { return columnas; }
    public void setColumnas(List<String> columnas) { this.columnas = columnas; }

    public List<List<Object>> getFilas() { return filas; }
    public void setFilas(List<List<Object>> filas) { this.filas = filas; }

    public List<Object> getTotales() { return totales; }
    public void setTotales(List<Object> totales) { this.totales = totales; }
}
