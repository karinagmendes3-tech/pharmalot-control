package com.pharmalot.pharmalotcontrol.controller;

import com.pharmalot.pharmalotcontrol.model.OpBase;
import com.pharmalot.pharmalotcontrol.model.ImplantacaoSemanal;
import com.pharmalot.pharmalotcontrol.model.SemanaProjeto;
import com.pharmalot.pharmalotcontrol.model.OpcoesProducao;
import com.pharmalot.pharmalotcontrol.repository.OpBaseRepository;
import com.pharmalot.pharmalotcontrol.repository.OpcenterEtapaRepository;
import com.pharmalot.pharmalotcontrol.repository.HistoricoProducaoRepository;
import com.pharmalot.pharmalotcontrol.repository.ImplantacaoSemanalRepository;
import com.pharmalot.pharmalotcontrol.service.IndicadoresProjetoService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

@Controller
public class RelatoriosController {
    private final OpBaseRepository ordens;
    private final OpcenterEtapaRepository etapas;
    private final HistoricoProducaoRepository historico;
    private final IndicadoresProjetoService projeto;
    private final ImplantacaoSemanalRepository implantacao;

    public RelatoriosController(OpBaseRepository ordens, OpcenterEtapaRepository etapas,
                                HistoricoProducaoRepository historico, IndicadoresProjetoService projeto,
                                ImplantacaoSemanalRepository implantacao) {
        this.ordens = ordens;
        this.etapas = etapas;
        this.historico = historico;
        this.projeto = projeto;
        this.implantacao = implantacao;
    }

    @GetMapping("/relatorios")
    public String relatorios(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
                             @RequestParam(defaultValue = "") String produto,
                             @RequestParam(name = "tipoLote", defaultValue = "TODOS") TipoLote tipoLote,
                             @RequestParam(required = false) Integer semana,
                             Model model) {
        model.addAttribute("inicio", inicio);
        model.addAttribute("fim", fim);
        model.addAttribute("produto", produto);
        model.addAttribute("tipoLote", tipoLote.name());
        model.addAttribute("semanaSelecionada", semana);
        model.addAttribute("semanasFiltro", SemanaProjeto.periodos());
        Integer semanaAtual = SemanaProjeto.numero(OpcoesProducao.hoje());
        boolean semanaInvalida = semana != null && (semana < 1 || semanaAtual == null || semana > semanaAtual);
        LocalDate semanaInicio = semana == null || semanaInvalida ? null : SemanaProjeto.segunda(semana);
        LocalDate semanaFim = semanaInicio == null ? null : semanaInicio.plusDays(6);
        LocalDate inicioPedido = semanaInicio == null || inicio != null && inicio.isAfter(semanaInicio) ? inicio : semanaInicio;
        LocalDate fimPedido = semanaFim == null || fim != null && fim.isBefore(semanaFim) ? fim : semanaFim;
        final LocalDate inicioEfetivo = inicioPedido == null || inicioPedido.isBefore(SemanaProjeto.INICIO)
                ? SemanaProjeto.INICIO : inicioPedido;
        final LocalDate fimEfetivo = fimPedido == null || fimPedido.isAfter(OpcoesProducao.hoje())
                ? OpcoesProducao.hoje() : fimPedido;
        boolean intervaloInvalido = semanaInvalida || inicioEfetivo.isAfter(fimEfetivo);
        model.addAttribute("inicioEfetivo", inicioEfetivo);
        model.addAttribute("fimEfetivo", fimEfetivo);
        model.addAttribute("inicioProjeto", SemanaProjeto.INICIO);
        model.addAttribute("intervaloInvalido", intervaloInvalido);

        var base = ordens.findAll();
        String termoProduto = chave(produto);
        var filtradas = base.stream()
                .filter(op -> !intervaloInvalido && corresponde(op, inicioEfetivo, fimEfetivo, termoProduto))
                .filter(op -> tipoLote == TipoLote.TODOS || classificarTipo(op.getDescricaoProduto()) == tipoLote)
                .toList();
        var numeros = filtradas.stream().map(OpBase::getOp).map(RelatoriosController::chave)
                .collect(Collectors.toSet());
        var lotes = new HashSet<String>();
        var status = new TreeMap<String, Integer>();
        var semanas = new TreeMap<LocalDate, Set<String>>();
        long desvios = 0;
        long comentarios = 0;
        for (OpBase op : filtradas) {
            status.merge(rotulo(op.getStatusOp()), 1, Integer::sum);
            desvios += Objects.requireNonNullElse(op.getQuantidadeDesvios(), 0);
            comentarios += Objects.requireNonNullElse(op.getQuantidadeComentarios(), 0);
            if (op.getLote() != null && !op.getLote().isBlank()) {
                String lote = chave(op.getLote());
                lotes.add(lote);
                if (op.getDataHoraCriacao() != null) {
                    LocalDate segunda = op.getDataHoraCriacao().toLocalDate()
                            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                    semanas.computeIfAbsent(segunda, dia -> new HashSet<>()).add(lote);
                }
            }
        }

        var processos = new TreeMap<String, Integer>();
        var emAndamentoPorEtapa = new TreeMap<String, Set<String>>();
        for (var processo : etapas.findAll()) {
            String numero = chave(processo.getNumeroOp());
            if (numeros.contains(numero)) {
                processos.merge(rotulo(processo.getStatus()), 1, Integer::sum);
                if ("Em andamento".equalsIgnoreCase(processo.getStatus())) {
                    emAndamentoPorEtapa.computeIfAbsent(rotulo(processo.getEtapa()), nome -> new HashSet<>()).add(numero);
                }
            }
        }

        long abandonados = 0;
        long pendentes = 0;
        var justificativas = new TreeMap<String, Integer>();
        var registros = historico.findAllByOrderByDataHoraRegistroDesc();
        for (var registro : registros) {
            if ("Abandonado".equalsIgnoreCase(registro.getStatusProcesso())
                    && registro.getOrdemProducao() != null
                    && numeros.contains(chave(registro.getOrdemProducao().getNumeroOp()))) {
                abandonados++;
                String justificativa = registro.getJustificativaSupervisor();
                if (justificativa == null || justificativa.isBlank()) {
                    pendentes++;
                } else {
                    justificativas.merge(justificativa.strip(), 1, Integer::sum);
                }
            }
        }

        var formato = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        var evolucao = new LinkedHashMap<String, Integer>();
        semanas.forEach((dia, valores) -> evolucao.put(dia.format(formato), valores.size()));
        var porEtapa = new TreeMap<String, Integer>();
        emAndamentoPorEtapa.forEach((etapa, ops) -> porEtapa.put(etapa, ops.size()));

        model.addAttribute("totalOps", filtradas.size());
        model.addAttribute("totalLotes", lotes.size());
        model.addAttribute("desvios", desvios);
        model.addAttribute("comentarios", comentarios);
        model.addAttribute("abandonados", abandonados);
        model.addAttribute("pendentes", pendentes);
        model.addAttribute("ultimaImportacao", base.stream().map(OpBase::getDataImportacao)
                .filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null));
        var graficoEtapas = Grafico.ranking("OPs em andamento por etapa (exportação)", porEtapa);
        model.addAttribute("graficoEtapas", graficoEtapas);
        model.addAttribute("graficosComplementares", List.of(
                Grafico.percentual("Status das OPs na exportação", status),
                Grafico.barras("Lotes na exportação por semana de criação", evolucao),
                Grafico.percentual("Situação dos processos exportados", processos),
                graficoEtapas
        ));
        model.addAttribute("graficoJustificativas", Grafico.ranking("Justificativas de abandonos legados", justificativas));
        var resumoProjeto = projeto.resumir(registros, intervaloInvalido ? OpcoesProducao.hoje().plusDays(1) : inicioEfetivo,
                intervaloInvalido ? OpcoesProducao.hoje() : fimEfetivo, lote ->
                !intervaloInvalido && correspondeProduto(lote.codigoProduto(), lote.descricaoProduto(), termoProduto)
                        && (tipoLote == TipoLote.TODOS || classificarTipo(lote.descricaoProduto()) == tipoLote), base);
        model.addAttribute("resumoProjeto", resumoProjeto);
        model.addAttribute("semanasProjeto", resumoProjeto.semanas());
        model.addAttribute("projetoMaximo", resumoProjeto.semanas().stream()
                .mapToInt(IndicadoresProjetoService.Semana::total).max().orElse(1));
        var graficoMaquinas = Grafico.ranking("OPs por máquina informada (InfoTeuto)", resumoProjeto.maquinas());
        model.addAttribute("graficoMaquinas", graficoMaquinas);
        model.addAttribute("rankingsProducao", List.of(graficoMaquinas, graficoEtapas));
        model.addAttribute("rankingsInterrupcoes", List.of(
                Grafico.ranking("Motivos das interrupções atuais", resumoProjeto.causas()),
                Grafico.ranking("Interrupções atuais por etapa", resumoProjeto.etapasInterrompidas())));
        var semanasImplantacao = implantacao.findAllByOrderBySemanaAsc().stream()
                .map(ImplantacaoLinha::de).toList();
        model.addAttribute("implantacaoSemanal", semanasImplantacao);
        model.addAttribute("implantacaoAtual", semanasImplantacao.isEmpty() ? null : semanasImplantacao.getLast());
        return "relatorios";
    }

    private static boolean corresponde(OpBase op, LocalDate inicio, LocalDate fim, String produto) {
        var dia = op.getDataHoraCriacao() == null ? null : op.getDataHoraCriacao().toLocalDate();
        return (inicio == null || dia != null && !dia.isBefore(inicio))
                && (fim == null || dia != null && !dia.isAfter(fim))
                && correspondeProduto(op.getProduto(), op.getDescricaoProduto(), produto);
    }

    private static boolean correspondeProduto(String codigo, String descricao, String produto) {
        return produto.isEmpty() || chave(codigo).contains(produto) || chave(descricao).contains(produto);
    }

    private static TipoLote classificarTipo(String descricaoProduto) {
        String descricao = chave(descricaoProduto);
        if (descricao.isEmpty()) {
            return TipoLote.SEM_CLASSIFICACAO;
        }
        return descricao.startsWith("SA") ? TipoLote.SEMIACABADO : TipoLote.ACABADO;
    }

    public enum TipoLote {
        TODOS, ACABADO, SEMIACABADO, SEM_CLASSIFICACAO
    }

    private static String chave(String valor) {
        return valor == null ? "" : valor.strip().toUpperCase(Locale.ROOT);
    }

    private static String rotulo(String valor) {
        return valor == null || valor.isBlank() ? "Sem status" : valor.strip();
    }

    public record ImplantacaoLinha(int semana, int maquinasImplementadas, int opcenter, int papel,
                                  int total, int percentualMaquinas, String percentualOpcenter) {
        public static ImplantacaoLinha de(ImplantacaoSemanal linha) {
            return new ImplantacaoLinha(linha.getSemana(), linha.getMaquinasImplementadas(),
                    linha.getOpcenter(), linha.getPapel(), linha.getTotal(), linha.getPercentualMaquinas(),
                    linha.getTotal() == 0 ? "—" : String.format(Locale.forLanguageTag("pt-BR"), "%.1f%%",
                            100.0 * linha.getOpcenter() / linha.getTotal()));
        }
    }

    public record Barra(String rotulo, int quantidade, String percentual) {}

    public record Grafico(String titulo, int escala, List<Barra> barras) {
        public List<Barra> principais(int limite) { return barras.stream().limit(limite).toList(); }
        static Grafico ranking(String titulo, Map<String, Integer> valores) {
            Map<String, Integer> emOrdem = new LinkedHashMap<>();
            valores.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()
                    .thenComparing(Map.Entry.comparingByKey())).forEach(e -> emOrdem.put(e.getKey(), e.getValue()));
            return barras(titulo, emOrdem);
        }
        static Grafico percentual(String titulo, Map<String, Integer> valores) {
            int total = valores.values().stream().mapToInt(Integer::intValue).sum();
            return new Grafico(titulo, Math.max(1, total), valores.entrySet().stream()
                    .map(item -> new Barra(item.getKey(), item.getValue(),
                            String.format(Locale.forLanguageTag("pt-BR"), "%.1f%%", 100.0 * item.getValue() / total)))
                    .toList());
        }

        static Grafico barras(String titulo, Map<String, Integer> valores) {
            int maior = valores.values().stream().mapToInt(Integer::intValue).max().orElse(1);
            return new Grafico(titulo, Math.max(1, maior), valores.entrySet().stream()
                    .map(item -> new Barra(item.getKey(), item.getValue(), null)).toList());
        }
    }
}
