package com.sigem.backend.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Respuesta del Asistente IA (contrato versión 1). {@code tipo} es "texto" (solo {@code mensaje}) o
 * "informe" (título, período, secciones con tablas, análisis). En ambos casos {@code metricasUsadas}
 * y {@code calculadoEn} dicen de dónde salen los datos. PDF y Excel se arman desde esta estructura.
 */
public class ChatIaRespuestaDTO {

    public static final int VERSION = 1;
    public static final String TIPO_TEXTO = "texto";
    public static final String TIPO_INFORME = "informe";

    private int version = VERSION;
    private String tipo;
    private String mensaje;
    private String titulo;
    private String periodo;
    private List<SeccionInformeDTO> secciones;
    private String analisis;
    private List<ConsultaMetricaDTO> metricasUsadas;
    /** UTC, como el resto de las fechas del servidor. */
    private LocalDateTime calculadoEn;
    private String modelo;

    public static ChatIaRespuestaDTO texto(String mensaje) {
        ChatIaRespuestaDTO respuesta = new ChatIaRespuestaDTO();
        respuesta.setTipo(TIPO_TEXTO);
        respuesta.setMensaje(mensaje);
        return respuesta;
    }

    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }

    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }

    public String getMensaje() { return mensaje; }
    public void setMensaje(String mensaje) { this.mensaje = mensaje; }

    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }

    public String getPeriodo() { return periodo; }
    public void setPeriodo(String periodo) { this.periodo = periodo; }

    public List<SeccionInformeDTO> getSecciones() { return secciones; }
    public void setSecciones(List<SeccionInformeDTO> secciones) { this.secciones = secciones; }

    public String getAnalisis() { return analisis; }
    public void setAnalisis(String analisis) { this.analisis = analisis; }

    public List<ConsultaMetricaDTO> getMetricasUsadas() { return metricasUsadas; }
    public void setMetricasUsadas(List<ConsultaMetricaDTO> metricasUsadas) { this.metricasUsadas = metricasUsadas; }

    public LocalDateTime getCalculadoEn() { return calculadoEn; }
    public void setCalculadoEn(LocalDateTime calculadoEn) { this.calculadoEn = calculadoEn; }

    public String getModelo() { return modelo; }
    public void setModelo(String modelo) { this.modelo = modelo; }
}
