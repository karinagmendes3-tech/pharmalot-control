package com.pharmalot.pharmalotcontrol.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "producao_infoteuto")
public class ProducaoInfoTeuto {
    @Id
    @Column(length = 64)
    private String numeroOp;

    private String codigoProduto;
    private String descricaoProduto;
    private String lote;
    private LocalDate dataProducao;
    private String situacao;
    private String causa;
    private String maquina;

    protected ProducaoInfoTeuto() {
    }

    public ProducaoInfoTeuto(String numeroOp, String codigoProduto, String descricaoProduto,
                              String lote, LocalDate dataProducao) {
        this.numeroOp = numeroOp;
        this.codigoProduto = codigoProduto;
        this.descricaoProduto = descricaoProduto;
        this.lote = lote;
        this.dataProducao = dataProducao;
    }

    public String getNumeroOp() { return numeroOp; }
    public String getCodigoProduto() { return codigoProduto; }
    public String getDescricaoProduto() { return descricaoProduto; }
    public String getLote() { return lote; }
    public LocalDate getDataProducao() { return dataProducao; }
    public String getSituacao() { return situacao; }
    public String getCausa() { return causa; }
    public String getMaquina() { return maquina; }

    public void avaliar(String situacao, String causa, String maquina) {
        this.situacao = situacao;
        this.causa = causa;
        this.maquina = maquina;
    }
}
