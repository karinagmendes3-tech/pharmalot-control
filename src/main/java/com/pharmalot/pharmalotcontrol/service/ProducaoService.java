package com.pharmalot.pharmalotcontrol.service;

import com.pharmalot.pharmalotcontrol.model.HistoricoProducao;
import com.pharmalot.pharmalotcontrol.model.OpBase;
import com.pharmalot.pharmalotcontrol.model.OpcoesProducao;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.Objects;
import com.pharmalot.pharmalotcontrol.model.RevisaoHistoricoProducao;
import com.pharmalot.pharmalotcontrol.repository.RevisaoHistoricoProducaoRepository;
import com.pharmalot.pharmalotcontrol.model.EvidenciaProducao;
import com.pharmalot.pharmalotcontrol.repository.EvidenciaProducaoRepository;
import org.springframework.transaction.annotation.Isolation;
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
    private final EvidenciaProducaoRepository evidencias;
    private final RevisaoHistoricoProducaoRepository revisoes;

    public ProducaoService(
            OrdemProducaoRepository ordemRepository,
            HistoricoProducaoRepository historicoRepository,
            OpBaseService opBaseService, AuditoriaService auditoria, ProducaoInfoTeutoRepository infoTeuto,
            EvidenciaProducaoRepository evidencias, RevisaoHistoricoProducaoRepository revisoes) {

        this.ordemRepository = ordemRepository;
        this.historicoRepository = historicoRepository;
        this.opBaseService = opBaseService;
        this.auditoria = auditoria;
        this.infoTeuto = infoTeuto;
        this.evidencias = evidencias;
        this.revisoes = revisoes;
    }


    /* =====================================
       BUSCAR OP
    ===================================== */

    public Optional<OrdemProducao> buscarPorOp(String numeroOp) {

        Optional<OrdemProducao> ordemExistente =
                ordemRepository.findByNumeroOpIgnoreCase(numeroOp.strip());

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

    public List<OrdemProducao> buscarPorLote(String lote) {
        var resultados = new LinkedHashMap<String, OrdemProducao>();
        ordemRepository.findByLoteIgnoreCaseOrderByNumeroOpAsc(lote).forEach(o ->
                resultados.put(o.getNumeroOp().toUpperCase(Locale.ROOT), o));
        opBaseService.buscarPorLote(lote).forEach(o -> buscarPorOp(o.getOp()).ifPresent(ordem ->
                resultados.putIfAbsent(ordem.getNumeroOp().toUpperCase(Locale.ROOT), ordem)));
        infoTeuto.findByLoteIgnoreCaseOrderByNumeroOpAsc(lote).forEach(o -> buscarPorOp(o.getNumeroOp()).ifPresent(ordem ->
                resultados.putIfAbsent(ordem.getNumeroOp().toUpperCase(Locale.ROOT), ordem)));
        return List.copyOf(resultados.values());
    }

    public Integer desviosImportados(String op) {
        return opBaseService.buscarPorOp(op).map(OpBase::getQuantidadeDesvios).orElse(null);
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    public OrdemProducao salvarAtualizacao(String numeroOp, String codigo, String descricao, String lote,
            String statusOp, String etapa, String status, String motivo, String operador,
            String observacao, LocalDate dataAtualizacao) {
        return salvarAtualizacao(numeroOp, codigo, descricao, lote, statusOp, etapa, status, motivo,
                operador, observacao, dataAtualizacao, null);
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    public OrdemProducao salvarAtualizacao(String numeroOp, String codigo, String descricao, String lote,
            String statusOp, String etapa, String status, String motivo, String operador,
            String observacao, LocalDate dataAtualizacao, String fotoEvidencia) {
        String op = textoObrigatorio(numeroOp, "Número da OP", 64).toUpperCase(Locale.ROOT);
        String statusCanonico = OpcoesProducao.exigir(OpcoesProducao.STATUS, status, "Selecione o status do processo.");
        byte[] imagem = EvidenciaImagem.preparar(fotoEvidencia, statusCanonico);
        String etapaCanonica = OpcoesProducao.exigir(OpcoesProducao.ETAPAS, etapa, "Selecione a etapa.");
        String motivoCanonico = "Interrompido".equals(statusCanonico)
                ? OpcoesProducao.exigir(OpcoesProducao.MOTIVOS, motivo, "Selecione o motivo da interrupção.") : null;
        String statusOpCanonico = OpcoesProducao.exigir(OpcoesProducao.STATUS_OP, statusOp, "Selecione o status da OP.");
        if (dataAtualizacao == null || dataAtualizacao.isAfter(OpcoesProducao.hoje()))
            throw new IllegalArgumentException("Informe uma data de atualização até hoje.");
        if (observacao != null && observacao.strip().length() > 255)
            throw new IllegalArgumentException("A observação pode ter até 255 caracteres.");
        // Reconsulta o banco no momento da gravação. Campos conhecidos nunca são sobrescritos pelo formulário.
        OrdemProducao ordem = buscarPorOp(op).orElseGet(() -> {
            var nova = new OrdemProducao();
            nova.setNumeroOp(op);
            nova.setCodigoProduto(textoObrigatorio(codigo, "Código do produto", 255));
            nova.setDescricaoProduto(textoObrigatorio(descricao, "Descrição do produto", 255));
            nova.setLote(textoObrigatorio(lote, "Lote", 255));
            nova.setOrigemDados("MANUAL");
            return nova;
        });
        ordem.setStatusOp(statusOpCanonico);
        if (ordem.getDataCriacao() == null) ordem.setDataCriacao(OpcoesProducao.agora());
        OrdemProducao salva = ordemRepository.save(ordem);
        var registro = new HistoricoProducao();
        registro.setOrdemProducao(salva);
        registro.setEtapa(etapaCanonica);
        registro.setStatusProcesso(statusCanonico);
        registro.setMotivoInterrupcao(motivoCanonico);
        registro.setQuantidadeDesvios(desviosImportados(op));
        registro.setOperador(operador);
        registro.setObservacao(observacao == null ? null : observacao.strip());
        registro.setDataHoraRegistro(OpcoesProducao.agora());
        registro.setDataAtualizacao(dataAtualizacao);
        registro.registrarDataProducao(infoTeuto.findById(op)
                .map(com.pharmalot.pharmalotcontrol.model.ProducaoInfoTeuto::getDataProducao).orElse(null), salva);
        var registroSalvo = historicoRepository.save(registro);
        if (imagem != null) evidencias.save(new EvidenciaProducao(registroSalvo, imagem));
        auditoria.registrar(operador, "Lote atualizado", "OP %s · Lote %s · Registro %s · %s%s"
                .formatted(salva.getNumeroOp(), salva.getLote(), registroSalvo.getId(), statusCanonico,
                        imagem != null ? " · Evidência fotográfica" : ""));
        return salva;
    }

    public Optional<HistoricoProducao> buscarRegistro(Long id) {
        return historicoRepository.findById(id);
    }

    // A atualização é um novo evento. O registro anterior (inclusive a validação) permanece intacto.
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public OrdemProducao atualizarDoHistorico(Long id, String numeroOp, String codigo, String descricao, String lote,
            String statusOp, String etapa, String status, String motivo, String operador,
            String observacao, LocalDate dataAtualizacao) {
        return atualizarDoHistorico(id, numeroOp, codigo, descricao, lote, statusOp, etapa, status,
                motivo, operador, observacao, dataAtualizacao, null);
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    public OrdemProducao atualizarDoHistorico(Long id, String numeroOp, String codigo, String descricao, String lote,
            String statusOp, String etapa, String status, String motivo, String operador,
            String observacao, LocalDate dataAtualizacao, String fotoEvidencia) {
        var anterior = historicoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Registro não encontrado."));
        if (numeroOp == null || !anterior.getOrdemProducao().getNumeroOp().equalsIgnoreCase(numeroOp.strip()))
            throw new IllegalArgumentException("A OP deve corresponder ao registro selecionado.");
        if (dataAtualizacao == null || anterior.getDataExibicao() != null && dataAtualizacao.isBefore(anterior.getDataExibicao()))
            throw new IllegalArgumentException("A nova data não pode ser anterior à atualização selecionada.");
        var salva = salvarAtualizacao(numeroOp, codigo, descricao, lote, statusOp, etapa, status, motivo, operador,
                observacao, dataAtualizacao, fotoEvidencia);
        auditoria.registrar(operador, "Atualização a partir do histórico", "OP %s · Registro de origem %s"
                .formatted(salva.getNumeroOp(), id));
        return salva;
    }

    // Correção da linha: não cria outra atualização produtiva e não altera a imagem existente.
    @Transactional
    public boolean corrigirHistorico(Long id, String token, LocalDate data, String etapa,
            String status, String motivo, String observacao, String usuario) {
        var registro = historicoRepository.bloquearPorId(id)
                .orElseThrow(() -> new IllegalArgumentException("Registro não encontrado."));
        conferirToken(registro, token);
        if (data == null || data.isAfter(OpcoesProducao.hoje()))
            throw new IllegalArgumentException("Informe uma data de atualização até hoje.");

        // Dados legados podem ser mantidos ao corrigir somente a observação.
        String etapaNova = Objects.equals(Objects.toString(registro.getEtapa(), ""), etapa)
                ? registro.getEtapa() : OpcoesProducao.exigir(OpcoesProducao.ETAPAS, etapa, "Selecione a etapa.");
        String statusNovo = Objects.equals(Objects.toString(registro.getStatusProcesso(), ""), status)
                ? registro.getStatusProcesso() : OpcoesProducao.exigir(OpcoesProducao.STATUS, status, "Selecione o status.");
        String motivoNovo;
        if ("Interrompido".equals(statusNovo)) {
            if (Objects.equals(statusNovo, registro.getStatusProcesso())
                    && Objects.equals(Objects.toString(registro.getMotivoInterrupcao(), ""), motivo)) {
                motivoNovo = registro.getMotivoInterrupcao();
            } else {
                motivoNovo = OpcoesProducao.exigir(OpcoesProducao.MOTIVOS, motivo, "Selecione o motivo da interrupção.");
            }
        } else {
            motivoNovo = Objects.equals(statusNovo, registro.getStatusProcesso())
                    ? registro.getMotivoInterrupcao() : null;
        }

        String observacaoNova = observacao == null ? "" : observacao.strip();
        if (observacaoNova.length() > 255)
            throw new IllegalArgumentException("A observação pode ter até 255 caracteres.");
        boolean dadosAlterados = !Objects.equals(data, registro.getDataExibicao())
                || !Objects.equals(etapaNova, registro.getEtapa())
                || !Objects.equals(statusNovo, registro.getStatusProcesso())
                || !Objects.equals(motivoNovo, registro.getMotivoInterrupcao());
        boolean textoAlterado = !Objects.equals(observacaoNova, Objects.toString(registro.getObservacao(), "").strip());
        if (!dadosAlterados && !textoAlterado) return false;
        // Não permite mudar dados produtivos para combinações incompletas/legadas.
        if (dadosAlterados) {
            OpcoesProducao.exigir(OpcoesProducao.ETAPAS, etapaNova, "Selecione uma etapa válida.");
            OpcoesProducao.exigir(OpcoesProducao.STATUS, statusNovo, "Selecione um status válido.");
            if ("Interrompido".equals(statusNovo))
                motivoNovo = OpcoesProducao.exigir(OpcoesProducao.MOTIVOS, motivoNovo, "Selecione o motivo da interrupção.");
        }
        String anterior = registro.estadoParaRevisao();
        if (dadosAlterados) {
            registro.setDataAtualizacao(data);
            registro.setEtapa(etapaNova);
            registro.setStatusProcesso(statusNovo);
            registro.setMotivoInterrupcao(motivoNovo);
            // Validação refere-se ao status/etapa/data/motivo. Observação isolada não a desfaz.
            registro.invalidarValidacao();
        }
        if (textoAlterado) registro.setObservacao(observacaoNova.isEmpty() ? null : observacaoNova);
        revisoes.save(new RevisaoHistoricoProducao(registro, usuario, anterior, registro.estadoParaRevisao()));
        auditoria.registrar(usuario, "Registro corrigido", "OP %s · Registro %s"
                .formatted(registro.getOrdemProducao().getNumeroOp(), id));
        return true;
    }

    private static void conferirToken(HistoricoProducao registro, String token) {
        if (!registro.getTokenEdicao().equals(token))
            throw new IllegalStateException("Este registro foi alterado por outro usuário. Atualize a página antes de editar novamente.");
    }

    @Transactional(readOnly = true)
    public Set<Long> registrosComRevisoes() { return Set.copyOf(revisoes.idsComRevisoes()); }

    @Transactional(readOnly = true)
    public List<RevisaoExibicao> buscarRevisoes(Long id) {
        var formato = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
        return revisoes.findByHistorico_IdOrderByDataHoraDescIdDesc(id).stream()
                .map(r -> new RevisaoExibicao(r.getUsuario(), r.getDataHora().format(formato),
                        r.getAnterior(), r.getPosterior())).toList();
    }

    public record RevisaoExibicao(String usuario, String dataHora, String anterior, String posterior) {}

    @Transactional(readOnly = true)
    public Set<Long> registrosComEvidencia() {
        return Set.copyOf(evidencias.idsComEvidencia());
    }

    @Transactional(readOnly = true)
    public Optional<byte[]> buscarEvidencia(Long historicoId) {
        return evidencias.findByHistorico_Id(historicoId).map(EvidenciaProducao::getImagem);
    }

    private static String textoObrigatorio(String valor, String campo, int limite) {
        if (valor == null || valor.isBlank() || valor.strip().length() > limite)
            throw new IllegalArgumentException("Informe " + campo + " (até " + limite + " caracteres).");
        return valor.strip();
    }

    @Transactional
    public void validarRegistro(Long id, String usuario) {
        validarRegistro(id, usuario, null);
    }

    @Transactional
    public void validarRegistro(Long id, String usuario, String token) {
        var registro = historicoRepository.bloquearPorId(id)
                .orElseThrow(() -> new IllegalArgumentException("Registro não encontrado."));
        if (token != null) conferirToken(registro, token);
        if (OpcoesProducao.opcao(OpcoesProducao.STATUS, registro.getStatusProcesso()).isEmpty())
            throw new IllegalArgumentException("Este registro usa um status antigo e não pode ser validado.");
        registro.validar(usuario);
        auditoria.registrar(usuario, "Status validado", "OP %s · Registro %s"
                .formatted(registro.getOrdemProducao().getNumeroOp(), id));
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
                        .bloquearPorId(historicoId)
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
