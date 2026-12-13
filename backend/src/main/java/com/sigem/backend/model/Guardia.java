package com.sigem.backend.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "guardias")
public class Guardia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @UsuarioResumidoJson
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "enfermero_id", nullable = false)
    private Usuario enfermero;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "movil_id")
    private Movil movil;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_guardia", nullable = false)
    private TipoGuardia tipoGuardia = TipoGuardia.MOVIL;

    @Column(nullable = false)
    private String turno;

    @Column(name = "fecha_inicio", nullable = false)
    private LocalDateTime fechaInicio;

    @Column(name = "fecha_fin")
    private LocalDateTime fechaFin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private GuardiaEstado estado;

    /** Fin del turno según el catálogo (UTC, igual que fechaInicio). */
    @Column(name = "fecha_fin_programada")
    private LocalDateTime fechaFinProgramada;

    /** El turno venció con incidentes activos: la guardia sigue hasta resolverlos. */
    @Column(name = "turno_excedido", nullable = false)
    private boolean turnoExcedido = false;

    /** La cerró el sistema al terminar el turno (no el enfermero). */
    @Column(name = "cierre_automatico", nullable = false)
    private boolean cierreAutomatico = false;

    /** Excepción al control del móvil: permite aceptar un incidente sin el control. Se limpia al finalizar la atención. */
    @Column(name = "motivo_excepcion_control", length = 500)
    private String motivoExcepcionControl;

    @Column(name = "fecha_excepcion_control")
    private LocalDateTime fechaExcepcionControl;

    /** Incidente que se aceptó usando la excepción: mientras tenga valor, la excepción ya está en uso. */
    @Column(name = "incidente_excepcion_id")
    private Long incidenteExcepcionId;

    public LocalDateTime getFechaFinProgramada() { return fechaFinProgramada; }
    public void setFechaFinProgramada(LocalDateTime fechaFinProgramada) { this.fechaFinProgramada = fechaFinProgramada; }
    public boolean isTurnoExcedido() { return turnoExcedido; }
    public void setTurnoExcedido(boolean turnoExcedido) { this.turnoExcedido = turnoExcedido; }
    public boolean isCierreAutomatico() { return cierreAutomatico; }
    public void setCierreAutomatico(boolean cierreAutomatico) { this.cierreAutomatico = cierreAutomatico; }
    public String getMotivoExcepcionControl() { return motivoExcepcionControl; }
    public void setMotivoExcepcionControl(String motivoExcepcionControl) { this.motivoExcepcionControl = motivoExcepcionControl; }
    public LocalDateTime getFechaExcepcionControl() { return fechaExcepcionControl; }
    public void setFechaExcepcionControl(LocalDateTime fechaExcepcionControl) { this.fechaExcepcionControl = fechaExcepcionControl; }
    public Long getIncidenteExcepcionId() { return incidenteExcepcionId; }
    public void setIncidenteExcepcionId(Long incidenteExcepcionId) { this.incidenteExcepcionId = incidenteExcepcionId; }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Usuario getEnfermero() {
        return enfermero;
    }

    public void setEnfermero(Usuario enfermero) {
        this.enfermero = enfermero;
    }

    public Movil getMovil() {
        return movil;
    }

    public void setMovil(Movil movil) {
        this.movil = movil;
    }

    public TipoGuardia getTipoGuardia() {
        return tipoGuardia;
    }

    public void setTipoGuardia(TipoGuardia tipoGuardia) {
        this.tipoGuardia = tipoGuardia;
    }

    public String getTurno() {
        return turno;
    }

    public void setTurno(String turno) {
        this.turno = turno;
    }

    public LocalDateTime getFechaInicio() {
        return fechaInicio;
    }

    public void setFechaInicio(LocalDateTime fechaInicio) {
        this.fechaInicio = fechaInicio;
    }

    public LocalDateTime getFechaFin() {
        return fechaFin;
    }

    public void setFechaFin(LocalDateTime fechaFin) {
        this.fechaFin = fechaFin;
    }

    public GuardiaEstado getEstado() {
        return estado;
    }

    public void setEstado(GuardiaEstado estado) {
        this.estado = estado;
    }
}
