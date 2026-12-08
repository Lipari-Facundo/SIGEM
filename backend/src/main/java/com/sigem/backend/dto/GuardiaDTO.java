package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public class GuardiaDTO {

    private Long movilId;
    @NotBlank(message = "Elegí un turno")
    @Size(max = 20, message = "Turno inválido")
    private String turno;

    public Long getMovilId() {
        return movilId;
    }

    public void setMovilId(Long movilId) {
        this.movilId = movilId;
    }

    public String getTurno() {
        return turno;
    }

    public void setTurno(String turno) {
        this.turno = turno;
    }
}
