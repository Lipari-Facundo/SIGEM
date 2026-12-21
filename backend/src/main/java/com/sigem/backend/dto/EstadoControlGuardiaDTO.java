package com.sigem.backend.dto;

public class EstadoControlGuardiaDTO {
    private boolean guardiaActiva;
    private boolean controlCompletado;
    private String movilNumeroInterno;
    /** Móvil como se muestra en pantalla: "Base Central - M-01". */
    private String movilEtiqueta;
    /** Excepción guardada en la guardia: permite aceptar un incidente sin el control. */
    private boolean excepcionActiva;
    private String motivoExcepcion;
    /** La excepción ya se usó para aceptar un incidente que sigue en curso: no habilita aceptar otro. */
    private boolean excepcionEnUso;

    public boolean isExcepcionActiva() { return excepcionActiva; }
    public void setExcepcionActiva(boolean excepcionActiva) { this.excepcionActiva = excepcionActiva; }
    public String getMotivoExcepcion() { return motivoExcepcion; }
    public void setMotivoExcepcion(String motivoExcepcion) { this.motivoExcepcion = motivoExcepcion; }
    public boolean isExcepcionEnUso() { return excepcionEnUso; }
    public void setExcepcionEnUso(boolean excepcionEnUso) { this.excepcionEnUso = excepcionEnUso; }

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

    public String getMovilEtiqueta() { return movilEtiqueta; }
    public void setMovilEtiqueta(String movilEtiqueta) { this.movilEtiqueta = movilEtiqueta; }
}
