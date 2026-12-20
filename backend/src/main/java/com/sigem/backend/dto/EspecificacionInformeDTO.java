package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Qué se consultó para armar un informe anterior: alcanza para pedir cambios sin reenviar las filas. */
public class EspecificacionInformeDTO {

    @Size(max = 200, message = "El título del informe puede tener hasta 200 caracteres")
    private String titulo;

    @Size(max = 6, message = "Un informe anterior puede tener hasta 6 consultas")
    @Valid
    private List<ConsultaMetricaDTO> consultas;

    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }

    public List<ConsultaMetricaDTO> getConsultas() { return consultas; }
    public void setConsultas(List<ConsultaMetricaDTO> consultas) { this.consultas = consultas; }
}
