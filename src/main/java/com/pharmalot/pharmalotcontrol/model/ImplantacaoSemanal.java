package com.pharmalot.pharmalotcontrol.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "implantacao_semanal")
public class ImplantacaoSemanal {
    @Id
    private Integer semana;

    @Column(nullable = false)
    private int maquinasImplementadas;

    @Column(nullable = false)
    private int opcenter;

    @Column(nullable = false)
    private int papel;

    @Column(nullable = false)
    private int percentualMaquinas;

    protected ImplantacaoSemanal() {
    }

    public ImplantacaoSemanal(int semana, int maquinasImplementadas, int opcenter, int papel, int percentualMaquinas) {
        this.semana = semana;
        this.maquinasImplementadas = maquinasImplementadas;
        this.opcenter = opcenter;
        this.papel = papel;
        this.percentualMaquinas = percentualMaquinas;
    }

    public Integer getSemana() { return semana; }
    public int getMaquinasImplementadas() { return maquinasImplementadas; }
    public int getOpcenter() { return opcenter; }
    public int getPapel() { return papel; }
    public int getPercentualMaquinas() { return percentualMaquinas; }
    public int getTotal() { return opcenter + papel; }
}
