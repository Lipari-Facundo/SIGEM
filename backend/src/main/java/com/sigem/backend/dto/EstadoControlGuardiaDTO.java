package com.sigem.backend.dto;

public class EstadoControlGuardiaDTO {
    private boolean guardiaActiva;
    private boolean controlCompletado;
    private String movilNumeroInterno;
    /** Excepción guardada en la guardia: permite aceptar un incidente sin el control. */
    private boolean excepcionActiva;
    private String motivoExcepcion;

    public boolean isExcepcionActiva() { return excepcionActiva; }
    public void setExcepcionActiva(boolean excepcionActiva) { this.excepcionActiva = excepcionActiva; }
    public String getMotivoExcepcion() { return motivoExcepcion; }
    public void setMotivoExcepcion(String motivoExcepcion) { this.motivoExcepcion = motivoExcepcion; }

    public boolean isGuardiaActiva() { return guardiaActiva; }
    public void setGuardiaActiva(boolean guardiaActiva) { this.guardiaActiva = guardiaActiva; }
    public boolean isControlCompletado() { return controlCompletado; }
    public void setControlCompletado(boolean controlCompletado) {
        this.controlCompletado = controlCompletado;
    }
    public String getMovilNumeroInterno() { return movilNumeroInterno; }
    public void setMovilNumeroInterno(String movilNumeroInterno) {
        this.movilNumeroInterno = movilNumeroInterno;
    }
}
