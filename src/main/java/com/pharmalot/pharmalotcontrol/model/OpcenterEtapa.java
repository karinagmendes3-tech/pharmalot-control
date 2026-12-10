package com.pharmalot.pharmalotcontrol.model;

import jakarta.persistence.*;

@Entity
@Table(name = "opcenter_etapa", indexes = @Index(columnList = "numero_op"))
public class OpcenterEtapa {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "numero_op", nullable = false)
    private String numeroOp;
    private String lote;
    private String etapa;
    private String status;
    private Integer desvios;

    protected OpcenterEtapa() {
    }

    public OpcenterEtapa(String numeroOp, String lote, String etapa, String status, Integer desvios) {
        this.numeroOp = numeroOp;
        this.lote = lote;
        this.etapa = etapa;
        this.status = status;
        this.desvios = desvios;
    }

    public String getNumeroOp() { return numeroOp; }
    public String getLote() { return lote; }
    public String getEtapa() { return etapa; }
    public String getStatus() { return status; }
    public Integer getDesvios() { return desvios; }
}
