package com.pharmalot.pharmalotcontrol.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "evento_auditoria", indexes = @Index(columnList = "usuario, id"))
public class EventoAuditoria {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String usuario;

    @Column(nullable = false, length = 60)
    private String acao;

    @Column(nullable = false, length = 255)
    private String referencia;

    @Column(nullable = false)
    private Instant instante;

    protected EventoAuditoria() {
    }

    public EventoAuditoria(String usuario, String acao, String referencia) {
        this.usuario = usuario;
        this.acao = acao;
        this.referencia = referencia;
        this.instante = Instant.now();
    }

    public String getUsuario() { return usuario; }
    public String getAcao() { return acao; }
    public String getReferencia() { return referencia; }
    public Instant getInstante() { return instante; }
}
