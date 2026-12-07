package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

public class ConsumoBatchDTO {

    private Long incidenteId;
    @NotEmpty(message = "Registrá al menos un insumo consumido")
    @Valid
    private List<ConsumoItemDTO> items;
    @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
    private String motivoExcepcionControl;
    @Size(max = 500, message = "Las observaciones no pueden superar 500 caracteres")
    private String observaciones;

    public Long getIncidenteId() { return incidenteId; }
    public void setIncidenteId(Long incidenteId) { this.incidenteId = incidenteId; }

    public List<ConsumoItemDTO> getItems() { return items; }
    public void setItems(List<ConsumoItemDTO> items) { this.items = items; }

    public String getMotivoExcepcionControl() { return motivoExcepcionControl; }
    public void setMotivoExcepcionControl(String motivoExcepcionControl) {
        this.motivoExcepcionControl = motivoExcepcionControl;
    }

    public String getObservaciones() { return observaciones; }
    public void setObservaciones(String observaciones) { this.observaciones = observaciones; }
}