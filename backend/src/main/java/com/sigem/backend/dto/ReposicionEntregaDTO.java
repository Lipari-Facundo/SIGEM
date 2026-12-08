package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

public class ReposicionEntregaDTO {
    @Valid
    private List<ReposicionEntregaItemDTO> items;
    @Size(max = 500, message = "Las observaciones no pueden superar 500 caracteres")
    private String observaciones;

    public List<ReposicionEntregaItemDTO> getItems() { return items; }
    public void setItems(List<ReposicionEntregaItemDTO> items) { this.items = items; }
    public String getObservaciones() { return observaciones; }
    public void setObservaciones(String observaciones) { this.observaciones = observaciones; }
}