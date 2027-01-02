package com.pharmalot.pharmalotcontrol.model;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.time.format.DateTimeFormatter;

@Entity
@Table(name = "historico_producao")
public class HistoricoProducao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "ordem_producao_id", nullable = false)
    private OrdemProducao ordemProducao;

    private String etapa;

    @Column(name = "status_processo")
    private String statusProcesso;

    @Column(name = "quantidade_desvios")
    private Integer quantidadeDesvios;

    private String operador;

    private String observacao;

    @Column(name = "data_hora_registro")
    private LocalDateTime dataHoraRegistro;

    @Column(name = "justificativa_supervisor", length = 2000)
    private String justificativaSupervisor;

    @Column(name = "supervisor_responsavel")
    private String supervisorResponsavel;

    @Column(name = "data_hora_justificativa")
    private LocalDateTime dataHoraJustificativa;

    @Column(name = "data_producao")
    private LocalDate dataProducao;

    @Column(name = "lote_na_atualizacao")
    private String loteNaAtualizacao;

    @Column(name = "codigo_produto_na_atualizacao")
    private String codigoProdutoNaAtualizacao;

    @Column(name = "produto_na_atualizacao")
    private String produtoNaAtualizacao;

    @Column(name = "data_atualizacao")
    private LocalDate dataAtualizacao;

    @Column(name = "motivo_interrupcao")
    private String motivoInterrupcao;

    @Column(name = "validado_por")
    private String validadoPor;

    @Column(name = "validado_em")
    private LocalDateTime validadoEm;

    public LocalDate getDataAtualizacao() { return dataAtualizacao; }
    public void setDataAtualizacao(LocalDate data) { dataAtualizacao = data; }
    // Registros anteriores à melhoria não tinham uma data de atualização separada.
    public LocalDate getDataExibicao() {
        return dataAtualizacao != null ? dataAtualizacao :
                (dataHoraRegistro == null ? null : dataHoraRegistro.toLocalDate());
    }
    public Integer getSemanaAtualizacao() {
        return SemanaProjeto.numero(getDataExibicao());
    }
    public String getMotivoInterrupcao() { return motivoInterrupcao; }
    public void setMotivoInterrupcao(String motivo) { motivoInterrupcao = motivo; }
    public String getValidadoPor() { return validadoPor; }
    public LocalDateTime getValidadoEm() { return validadoEm; }
    public void validar(String usuario) {
        if (validadoEm != null) throw new IllegalStateException("Registro já validado.");
        validadoPor = usuario;
        validadoEm = OpcoesProducao.agora();
    }

    public void invalidarValidacao() {
        validadoPor = null;
        validadoEm = null;
    }

    // Token de concorrência sem mudar os registros legados ou acrescentar coluna de versão.
    public String getTokenEdicao() {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            for (Object campo : new Object[]{id, getDataExibicao(), etapa, statusProcesso, motivoInterrupcao,
                    observacao, validadoPor, validadoEm, justificativaSupervisor, supervisorResponsavel, dataHoraJustificativa}) {
                if (campo == null) { digest.update((byte) 0); continue; }
                digest.update((byte) 1);
                byte[] dados = campo.toString().getBytes(StandardCharsets.UTF_8);
                digest.update(java.nio.ByteBuffer.allocate(4).putInt(dados.length).array());
                digest.update(dados);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    public String estadoParaRevisao() {
        var data = getDataExibicao();
        var formato = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
        return String.join("\n",
                "Data da atualização: " + (data == null ? "—" : data.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))),
                "Etapa: " + Objects.toString(etapa, "—"),
                "Status: " + Objects.toString(statusProcesso, "—"),
                "Motivo: " + Objects.toString(motivoInterrupcao, "—"),
                "Observação: " + Objects.toString(observacao, "—"),
                "Validação: " + (validadoEm == null ? "Pendente" : Objects.toString(validadoPor, "—") + " · " + validadoEm.format(formato)));
    }

    public LocalDate getDataProducao() { return dataProducao; }
    public String getLoteNaAtualizacao() { return loteNaAtualizacao; }
    public String getCodigoProdutoNaAtualizacao() { return codigoProdutoNaAtualizacao; }
    public String getProdutoNaAtualizacao() { return produtoNaAtualizacao; }

    public Integer getSemanaProjeto() {
        return SemanaProjeto.numero(dataProducao);
    }

    public void registrarDataProducao(LocalDate data, OrdemProducao ordem) {
        dataProducao = data;
        loteNaAtualizacao = ordem.getLote();
        codigoProdutoNaAtualizacao = ordem.getCodigoProduto();
        produtoNaAtualizacao = ordem.getDescricaoProduto();
    }

    public HistoricoProducao() {
    }

    public Long getId() {
        return id;
    }

    public OrdemProducao getOrdemProducao() {
        return ordemProducao;
    }

    public void setOrdemProducao(OrdemProducao ordemProducao) {
        this.ordemProducao = ordemProducao;
    }

    public String getEtapa() {
        return etapa;
    }

    public void setEtapa(String etapa) {
        this.etapa = etapa;
    }

    public String getStatusProcesso() {
        return statusProcesso;
    }

    public void setStatusProcesso(String statusProcesso) {
        this.statusProcesso = statusProcesso;
    }

    public Integer getQuantidadeDesvios() {
        return quantidadeDesvios;
    }

    public void setQuantidadeDesvios(Integer quantidadeDesvios) {
        this.quantidadeDesvios = quantidadeDesvios;
    }

    public String getOperador() {
        return operador;
    }

    public void setOperador(String operador) {
        this.operador = operador;
    }

    public String getObservacao() {
        return observacao;
    }

    public void setObservacao(String observacao) {
        this.observacao = observacao;
    }

    public LocalDateTime getDataHoraRegistro() {
        return dataHoraRegistro;
    }

    public void setDataHoraRegistro(LocalDateTime dataHoraRegistro) {
        this.dataHoraRegistro = dataHoraRegistro;
    }

    public String getJustificativaSupervisor() {
        return justificativaSupervisor;
    }

    public void setJustificativaSupervisor(String justificativaSupervisor) {
        this.justificativaSupervisor = justificativaSupervisor;
    }

    public String getSupervisorResponsavel() {
        return supervisorResponsavel;
    }

    public void setSupervisorResponsavel(String supervisorResponsavel) {
        this.supervisorResponsavel = supervisorResponsavel;
    }

    public LocalDateTime getDataHoraJustificativa() {
        return dataHoraJustificativa;
    }

    public void setDataHoraJustificativa(LocalDateTime dataHoraJustificativa) {
        this.dataHoraJustificativa = dataHoraJustificativa;
    }
}