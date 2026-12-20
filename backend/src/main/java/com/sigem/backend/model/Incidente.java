package com.sigem.backend.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "incidentes")
public class Incidente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String titulo;

    @Column(columnDefinition = "text")
    private String descripcion;

    @Column(nullable = false)
    private String ubicacion;

    @Column(nullable = false)
    private String motivo;

    @Column(name = "paciente_nombre", nullable = false)
    private String pacienteNombre;

    @Column(name = "paciente_dni", nullable = false)
    private String pacienteDni;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PrioridadIncidente prioridad;

    @Column(name = "numero_incidente", nullable = false)
    private Long numeroIncidente;

    @UsuarioResumidoJson
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "asignado_a_id")
    private Usuario asignadoA;

    @UsuarioResumidoJson
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "creado_por_id")
    private Usuario creadoPor;

    /** Guardia de despacho activa de quien registró el incidente (null en los anteriores a esa guardia). */
    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "guardia_despacho_id")
    private Guardia guardiaDespacho;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "movil_id")
    private Movil movil;

    @Column(name = "fecha_asignacion", nullable = false)
    private LocalDateTime fechaAsignacion;

    @Column(name = "fecha_cierre")
    private LocalDateTime fechaCierre;

    @Column(name = "motivo_cancelacion", columnDefinition = "text")
    private String motivoCancelacion;

    @Column(name = "fecha_llegada_lugar")
    private LocalDateTime fechaLlegadaLugar;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoIncidente estado;

    @Transient
    private String motivoUltimoRechazo;

    /** Cómo volvió al despachador la última vez: RECHAZO o FIN_DE_TURNO (solo para mostrar). */
    @Transient
    private String tipoUltimaDevolucion;

    /** Bloqueo optimista: dos cambios simultáneos sobre el mismo incidente no se pisan. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public String getTipoUltimaDevolucion() { return tipoUltimaDevolucion; }
    public void setTipoUltimaDevolucion(String tipoUltimaDevolucion) { this.tipoUltimaDevolucion = tipoUltimaDevolucion; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }

    /** Motivo de la excepción con la que se aceptó sin el control del móvil (auditoría). */
    @Column(name = "motivo_excepcion_control", length = 500)
    private String motivoExcepcionControl;

    public String getMotivoExcepcionControl() { return motivoExcepcionControl; }
    public void setMotivoExcepcionControl(String motivoExcepcionControl) { this.motivoExcepcionControl = motivoExcepcionControl; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }

    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }

    public String getUbicacion() { return ubicacion; }
    public void setUbicacion(String ubicacion) { this.ubicacion = ubicacion; }

    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }

    public String getPacienteNombre() { return pacienteNombre; }
    public void setPacienteNombre(String pacienteNombre) { this.pacienteNombre = pacienteNombre; }

    public String getPacienteDni() { return pacienteDni; }
    public void setPacienteDni(String pacienteDni) { this.pacienteDni = pacienteDni; }

    public PrioridadIncidente getPrioridad() { return prioridad; }
    public void setPrioridad(PrioridadIncidente prioridad) { this.prioridad = prioridad; }

    public Long getNumeroIncidente() { return numeroIncidente; }
    public void setNumeroIncidente(Long numeroIncidente) { this.numeroIncidente = numeroIncidente; }

    public Usuario getAsignadoA() { return asignadoA; }
    public void setAsignadoA(Usuario asignadoA) { this.asignadoA = asignadoA; }

    public Usuario getCreadoPor() { return creadoPor; }
    public void setCreadoPor(Usuario creadoPor) { this.creadoPor = creadoPor; }

    public Guardia getGuardiaDespacho() { return guardiaDespacho; }
    public void setGuardiaDespacho(Guardia guardiaDespacho) { this.guardiaDespacho = guardiaDespacho; }

    /** Solo el id en el JSON: la guardia completa no hace falta y evita cargar la relación. */
    @com.fasterxml.jackson.annotation.JsonProperty("guardiaDespachoId")
    public Long getGuardiaDespachoId() { return guardiaDespacho == null ? null : guardiaDespacho.getId(); }

    public Movil getMovil() { return movil; }
    public void setMovil(Movil movil) { this.movil = movil; }

    public LocalDateTime getFechaAsignacion() { return fechaAsignacion; }
    public void setFechaAsignacion(LocalDateTime fechaAsignacion) { this.fechaAsignacion = fechaAsignacion; }

    public LocalDateTime getFechaCierre() { return fechaCierre; }
    public void setFechaCierre(LocalDateTime fechaCierre) { this.fechaCierre = fechaCierre; }

    public String getMotivoCancelacion() { return motivoCancelacion; }
    public void setMotivoCancelacion(String motivoCancelacion) { this.motivoCancelacion = motivoCancelacion; }

    public LocalDateTime getFechaLlegadaLugar() { return fechaLlegadaLugar; }
    public void setFechaLlegadaLugar(LocalDateTime fechaLlegadaLugar) {
        this.fechaLlegadaLugar = fechaLlegadaLugar;
    }

    public EstadoIncidente getEstado() { return estado; }
    public void setEstado(EstadoIncidente estado) { this.estado = estado; }

    public String getMotivoUltimoRechazo() { return motivoUltimoRechazo; }
    public void setMotivoUltimoRechazo(String motivoUltimoRechazo) {
        this.motivoUltimoRechazo = motivoUltimoRechazo;
    }
}
