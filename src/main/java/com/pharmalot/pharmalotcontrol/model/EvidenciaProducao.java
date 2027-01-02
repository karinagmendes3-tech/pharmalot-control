package com.pharmalot.pharmalotcontrol.model;

import jakarta.persistence.*;

/** Uma evidência por atualização, independente das demais atualizações da mesma OP. */
@Entity
@Table(name = "evidencia_producao")
public class EvidenciaProducao {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "historico_id", nullable = false, unique = true)
    private HistoricoProducao historico;

    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] imagem;

    protected EvidenciaProducao() {}

    public EvidenciaProducao(HistoricoProducao historico, byte[] imagem) {
        this.historico = historico;
        this.imagem = imagem;
    }

    public HistoricoProducao getHistorico() { return historico; }
    public byte[] getImagem() { return imagem; }
}
