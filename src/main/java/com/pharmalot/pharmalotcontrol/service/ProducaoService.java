package com.pharmalot.pharmalotcontrol.service;

import com.pharmalot.pharmalotcontrol.model.HistoricoProducao;
import com.pharmalot.pharmalotcontrol.model.OpBase;
import com.pharmalot.pharmalotcontrol.model.OrdemProducao;
import com.pharmalot.pharmalotcontrol.repository.HistoricoProducaoRepository;
import com.pharmalot.pharmalotcontrol.repository.OrdemProducaoRepository;
import com.pharmalot.pharmalotcontrol.repository.ProducaoInfoTeutoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.List;
import java.util.Optional;

@Service
public class ProducaoService {

    private final OrdemProducaoRepository ordemRepository;
    private final HistoricoProducaoRepository historicoRepository;
    private final OpBaseService opBaseService;
    private final AuditoriaService auditoria;
    private final ProducaoInfoTeutoRepository infoTeuto;

    public ProducaoService(
            OrdemProducaoRepository ordemRepository,
            HistoricoProducaoRepository historicoRepository,
            OpBaseService opBaseService, AuditoriaService auditoria, ProducaoInfoTeutoRepository infoTeuto) {

        this.ordemRepository = ordemRepository;
        this.historicoRepository = historicoRepository;
        this.opBaseService = opBaseService;
        this.auditoria = auditoria;
        this.infoTeuto = infoTeuto;
    }


    /* =====================================
       BUSCAR OP
    ===================================== */

    public Optional<OrdemProducao> buscarPorOp(String numeroOp) {

        Optional<OrdemProducao> ordemExistente =
                ordemRepository.findByNumeroOp(numeroOp);

        if (ordemExistente.isPresent()) {
            return ordemExistente;
        }

        Optional<OpBase> opBase =
                opBaseService.buscarPorOp(numeroOp);

        if (opBase.isPresent()) {

            OpBase base = opBase.get();

            OrdemProducao ordem = new OrdemProducao();

            ordem.setNumeroOp(base.getOp());

            ordem.setCodigoProduto(
                    base.getProduto()
            );

            ordem.setDescricaoProduto(
                    base.getDescricaoProduto()
            );

            ordem.setLote(
                    base.getLote()
            );

            ordem.setStatusOp(
                    base.getStatusOp()
            );

            ordem.setDataCriacao(
                    base.getDataHoraCriacao()
            );

            ordem.setOrigemDados(
                    "OPCENTER"
            );

            return Optional.of(ordem);
        }

        return infoTeuto.findById(numeroOp.strip().toUpperCase(Locale.ROOT)).map(base -> {
            var ordem = new OrdemProducao();
            ordem.setNumeroOp(base.getNumeroOp());
            ordem.setCodigoProduto(base.getCodigoProduto());
            ordem.setDescricaoProduto(base.getDescricaoProduto());
            ordem.setLote(base.getLote());
            ordem.setOrigemDados("INFOTEUTO");
            return ordem;
        });
    }


    public LocalDate buscarUltimaDataProducao(String numeroOp) {
        return historicoRepository
                .findFirstByOrdemProducao_NumeroOpIgnoreCaseAndDataProducaoIsNotNullOrderByDataHoraRegistroDescIdDesc(numeroOp)
                .map(HistoricoProducao::getDataProducao)
                .orElseGet(() -> infoTeuto.findById(numeroOp.strip().toUpperCase(Locale.ROOT))
                        .map(com.pharmalot.pharmalotcontrol.model.ProducaoInfoTeuto::getDataProducao)
                        .orElse(null));
    }

    /* =====================================
       SALVAR OP
    ===================================== */

    @Transactional
    public OrdemProducao salvarAtualizacao(OrdemProducao ordem, String etapa, String statusProcesso,
                                           Integer quantidadeDesvios, String operador, String observacao, LocalDate dataProducao) {
        OrdemProducao salva = ordemRepository.save(ordem);
        var registro = registrarEtapa(salva, etapa, statusProcesso, quantidadeDesvios, operador, observacao, dataProducao);
        auditoria.registrar(operador, "Lote atualizado", "OP %s · Lote %s · Registro %s · %s"
                .formatted(salva.getNumeroOp(), salva.getLote(), registro.getId(), statusProcesso));
        return salva;
    }

    private HistoricoProducao registrarEtapa(
            OrdemProducao ordem,
            String etapa,
            String statusProcesso,
            Integer quantidadeDesvios,
            String operador,
            String observacao, LocalDate dataProducao) {

        HistoricoProducao historico =
                new HistoricoProducao();

        historico.setOrdemProducao(
                ordem
        );

        historico.setEtapa(
                etapa
        );

        historico.setStatusProcesso(
                statusProcesso
        );

        historico.setQuantidadeDesvios(
                quantidadeDesvios
        );

        historico.setOperador(
                operador
        );

        historico.setObservacao(
                observacao
        );

        historico.setDataHoraRegistro(
                LocalDateTime.now()
        );

        historico.registrarDataProducao(dataProducao, ordem);
        return historicoRepository.save(
                historico
        );
    }


    /* =====================================
       HISTÓRICO DE UMA OP
    ===================================== */

    public List<HistoricoProducao> buscarHistorico(
            Long ordemId) {

        return historicoRepository
                .findByOrdemProducaoIdOrderByDataHoraRegistroAsc(
                        ordemId
                );
    }


    /* =====================================
       TODO O HISTÓRICO
    ===================================== */

    public List<HistoricoProducao> buscarTodoHistorico() {

        return historicoRepository
                .findAllByOrderByDataHoraRegistroDesc();
    }


    /* =====================================
       SALVAR JUSTIFICATIVA DO SUPERVISOR
    ===================================== */

    @Transactional
    public HistoricoProducao salvarJustificativaSupervisor(
            Long historicoId,
            String justificativa,
            String supervisor) {

        HistoricoProducao historico =
                historicoRepository
                        .findById(historicoId)
                        .orElseThrow(
                                () -> new IllegalArgumentException(
                                        "Registro de histórico não encontrado."
                                )
                        );

        /*
         * Como a justificativa deve ser utilizada
         * para registros abandonados, impedimos
         * justificativa em outros status.
         */
        if (!"Abandonado".equalsIgnoreCase(
                historico.getStatusProcesso())) {

            throw new IllegalStateException(
                    "A justificativa do supervisor só pode ser registrada para OPs abandonadas."
            );
        }

        historico.setJustificativaSupervisor(
                justificativa
        );

        historico.setSupervisorResponsavel(
                supervisor
        );

        historico.setDataHoraJustificativa(
                LocalDateTime.now()
        );

        var salva = historicoRepository.save(historico);
        auditoria.registrar(supervisor, "Justificativa salva", "OP %s · Registro %s"
                .formatted(salva.getOrdemProducao().getNumeroOp(), salva.getId()));
        return salva;
    }
}
