package com.sigem.backend.dto;

import com.sigem.backend.model.CategoriaInsumo;

import java.time.LocalDateTime;

public class ConsumoInsumoDTO {

    private Long id;
    private String insumoNombre;
    private CategoriaInsumo categoria;
    private Integer cantidad;
    private String enfermeroNombre;
    private Long incidenteId;
    private Long numeroIncidente;
    private String incidenteUbicacion;
    private String movilNumeroInterno;
    /** Móvil como se muestra en pantalla: "Base Central - M-01". */
    private String movilEtiqueta;
    private String loteId;
    private LocalDateTime fecha;
    private String motivoExcepcionControl;
    private String usuarioExcepcionControl;
    private LocalDateTime fechaExcepcionControl;
    private String observaciones;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getInsumoNombre() { return insumoNombre; }
    public void setInsumoNombre(String insumoNombre) { this.insumoNombre = insumoNombre; }

    public CategoriaInsumo getCategoria() { return categoria; }
    public void setCategoria(CategoriaInsumo categoria) { this.categoria = categoria; }

    public Integer getCantidad() { return cantidad; }
    public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }

    public String getEnfermeroNombre() { return enfermeroNombre; }
    public void setEnfermeroNombre(String enfermeroNombre) { this.enfermeroNombre = enfermeroNombre; }

    public Long getIncidenteId() { return incidenteId; }
    public void setIncidenteId(Long incidenteId) { this.incidenteId = incidenteId; }

    public Long getNumeroIncidente() { return numeroIncidente; }
    public void setNumeroIncidente(Long numeroIncidente) { this.numeroIncidente = numeroIncidente; }

    public String getIncidenteUbicacion() { return incidenteUbicacion; }
    public void setIncidenteUbicacion(String incidenteUbicacion) { this.incidenteUbicacion = incidenteUbicacion; }

    public String getLoteId() { return loteId; }
    public void setLoteId(String loteId) { this.loteId = loteId; }

    public LocalDateTime getFecha() { return fecha; }
    public void setFecha(LocalDateTime fecha) { this.fecha = fecha; }

    public String getMovilNumeroInterno() { return movilNumeroInterno; }
    public void setMovilNumeroInterno(String movilNumeroInterno) {
        this.movilNumeroInterno = movilNumeroInterno;
    }

    public String getMotivoExcepcionControl() { return motivoExcepcionControl; }
    public void setMotivoExcepcionControl(String motivoExcepcionControl) {
        this.motivoExcepcionControl = motivoExcepcionControl;
    }

    public String getUsuarioExcepcionControl() { return usuarioExcepcionControl; }
    public void setUsuarioExcepcionControl(String usuarioExcepcionControl) {
        this.usuarioExcepcionControl = usuarioExcepcionControl;
    }

    public LocalDateTime getFechaExcepcionControl() { return fechaExcepcionControl; }
    public void setFechaExcepcionControl(LocalDateTime fechaExcepcionControl) {
        this.fechaExcepcionControl = fechaExcepcionControl;
    }

    public String getObservaciones() { return observaciones; }
    public void setObservaciones(String observaciones) { this.observaciones = observaciones; }

    public String getMovilEtiqueta() { return movilEtiqueta; }
    public void setMovilEtiqueta(String movilEtiqueta) { this.movilEtiqueta = movilEtiqueta; }
}
