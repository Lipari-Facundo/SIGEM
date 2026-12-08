package com.sigem.backend.model;

import jakarta.persistence.*;

import java.time.Instant;

/** Token de un solo uso para restablecer la contraseña. Se guarda solo su hash. */
@Entity
@Table(name = "tokens_recuperacion")
public class TokenRecuperacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "token_hash", nullable = false, length = 64, unique = true)
    private String tokenHash;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "vence_en", nullable = false)
    private Instant venceEn;

    @Column(name = "usado_en")
    private Instant usadoEn;

    protected TokenRecuperacion() {
    }

    public TokenRecuperacion(Usuario usuario, String tokenHash, Instant creadoEn, Instant venceEn) {
        this.usuario = usuario;
        this.tokenHash = tokenHash;
        this.creadoEn = creadoEn;
        this.venceEn = venceEn;
    }

    public boolean esValido(Instant ahora) {
        return usadoEn == null && ahora.isBefore(venceEn);
    }

    public Long getId() { return id; }
    public Usuario getUsuario() { return usuario; }
    public String getTokenHash() { return tokenHash; }
    public Instant getCreadoEn() { return creadoEn; }
    public Instant getVenceEn() { return venceEn; }
    public Instant getUsadoEn() { return usadoEn; }
    public void setUsadoEn(Instant usadoEn) { this.usadoEn = usadoEn; }
}
