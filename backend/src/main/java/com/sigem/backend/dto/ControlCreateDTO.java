package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

public class ControlCreateDTO {

    @Size(max = 1000, message = "Las observaciones no pueden superar 1000 caracteres")

    private String observaciones;
    @Valid
    private List<ControlItemInputDTO> items;

    public String getObservaciones() {
        return observaciones;
    }

    public void setObservaciones(String observaciones) {
        this.observaciones = observaciones;
    }

    public List<ControlItemInputDTO> getItems() {
        return items;
    }

    public void setItems(List<ControlItemInputDTO> items) {
        this.items = items;
    }
}
