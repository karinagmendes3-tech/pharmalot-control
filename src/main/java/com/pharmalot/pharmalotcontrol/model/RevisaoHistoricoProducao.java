package com.pharmalot.pharmalotcontrol.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Trilha de correções: mantém os estados anterior e posterior do mesmo evento. */
@Entity
@Table(name = "revisao_historico_producao", indexes = @Index(columnList = "historico_id"))
public class RevisaoHistoricoProducao {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "historico_id", nullable = false)
    private HistoricoProducao historico;

    @Column(nullable = false, length = 64)
    private String usuario;

    @Column(name = "data_hora", nullable = false)
    private LocalDateTime dataHora;

    @Column(nullable = false, columnDefinition = "text")
    private String anterior;

    @Column(nullable = false, columnDefinition = "text")
    private String posterior;

    protected RevisaoHistoricoProducao() {}

    public RevisaoHistoricoProducao(HistoricoProducao historico, String usuario, String anterior, String posterior) {
        this.historico = historico;
        this.usuario = usuario;
        this.dataHora = OpcoesProducao.agora();
        this.anterior = anterior;
        this.posterior = posterior;
    }

    public String getUsuario() { return usuario; }
    public LocalDateTime getDataHora() { return dataHora; }
    public String getAnterior() { return anterior; }
    public String getPosterior() { return posterior; }
}
