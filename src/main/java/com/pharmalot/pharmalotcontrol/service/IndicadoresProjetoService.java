package com.pharmalot.pharmalotcontrol.service;

import com.pharmalot.pharmalotcontrol.model.HistoricoProducao;
import com.pharmalot.pharmalotcontrol.model.OpcoesProducao;
import com.pharmalot.pharmalotcontrol.model.OpBase;
import com.pharmalot.pharmalotcontrol.model.SemanaProjeto;
import com.pharmalot.pharmalotcontrol.repository.ProducaoInfoTeutoRepository;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Predicate;

@Service
public class IndicadoresProjetoService {
    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final ProducaoInfoTeutoRepository infoTeuto;
    public IndicadoresProjetoService(ProducaoInfoTeutoRepository infoTeuto) { this.infoTeuto = infoTeuto; }

    public Resumo resumir(List<HistoricoProducao> historico, LocalDate inicio, LocalDate fim,
                          Predicate<ProducaoReal> corresponde) {
        return resumir(historico, inicio, fim, corresponde, List.of());
    }

    public Resumo resumir(List<HistoricoProducao> historico, LocalDate inicio, LocalDate fim,
                          Predicate<ProducaoReal> corresponde, List<OpBase> exportacaoOpcenter) {
        // A integração é evidenciada pela presença do mesmo par OP/lote na exportação importada.
        var integrados = new HashSet<ChaveOpLote>();
        for (var op : exportacaoOpcenter) {
            var par = new ChaveOpLote(chave(op.getOp()), chave(op.getLote()));
            if (!par.op().isEmpty() && !par.lote().isEmpty()) integrados.add(par);
        }

        // A planilha InfoTeuto é a única fonte do denominador e da semana de produção.
        var porOp = new LinkedHashMap<String, ProducaoReal>();
        for (var base : infoTeuto.findAll()) {
            String op = chave(base.getNumeroOp());
            if (op.isEmpty() || base.getDataProducao() == null) continue;
            var dados = new ProducaoReal(base.getLote(), base.getCodigoProduto(), base.getDescricaoProduto(),
                    base.getDataProducao(), base.getSituacao(), base.getCausa(), base.getMaquina());
            porOp.merge(op, dados, (a,b) -> b.data().isBefore(a.data()) ? b : a);
        }

        // Considera a atualização efetiva mais recente. Desempate: instante de gravação e ID.
        var recentes = new HashMap<ChaveOpLote, HistoricoProducao>();
        Comparator<HistoricoProducao> ordem = Comparator
                .comparing(HistoricoProducao::getDataExibicao, Comparator.nullsFirst(Comparator.<LocalDate>naturalOrder()))
                .thenComparing(HistoricoProducao::getDataHoraRegistro, Comparator.nullsFirst(Comparator.<LocalDateTime>naturalOrder()))
                .thenComparing(HistoricoProducao::getId, Comparator.nullsFirst(Comparator.<Long>naturalOrder()));
        for (var registro : historico) {
            if (registro.getOrdemProducao() == null || registro.getDataExibicao() == null) continue;
            if (registro.getDataExibicao().isAfter(OpcoesProducao.hoje())) continue;
            String op = chave(registro.getOrdemProducao().getNumeroOp());
            String loteRegistro = registro.getLoteNaAtualizacao() == null ?
                    registro.getOrdemProducao().getLote() : registro.getLoteNaAtualizacao();
            var par = new ChaveOpLote(op, chave(loteRegistro));
            if (!par.op().isEmpty() && !par.lote().isEmpty())
                recentes.merge(par, registro, (a,b) -> ordem.compare(a,b) >= 0 ? a : b);
        }
        var contagens = new TreeMap<Integer, int[]>();
        var integracaoSemanal = new TreeMap<Integer, Integer>();
        var porEtapaInterrompida = new TreeMap<String, Integer>();
        var interrupcoes = new ArrayList<Interrupcao>();
        LocalDate ultimaProducao = porOp.values().stream().map(ProducaoReal::data)
                .filter(d -> !d.isAfter(OpcoesProducao.hoje())).max(Comparator.naturalOrder()).orElse(null);
        var causas = new TreeMap<String, Integer>();
        var maquinas = new TreeMap<String, Integer>();
        int[] total = new int[4];
        int[] totalIntegrados = new int[4];
        if (inicio != null && fim != null && inicio.isAfter(fim))
            return new Resumo(List.of(), 0, 0, 0, 0, causas, maquinas,
                    new Integracao(0, 0, 0, 0, 0, !integrados.isEmpty()),
                    ultimaProducao, Map.of(), List.of());
        LocalDate hoje = OpcoesProducao.hoje();
        for (var entrada : porOp.entrySet()) {
            var lote = entrada.getValue();
            Integer semana = SemanaProjeto.numero(lote.data());
            if (semana == null || lote.data().isAfter(hoje) || (inicio != null && lote.data().isBefore(inicio))
                    || (fim != null && lote.data().isAfter(fim)) || !corresponde.test(lote)) continue;
            var par = new ChaveOpLote(entrada.getKey(), chave(lote.lote()));
            var registro = recentes.get(par);
            String status = registro == null ? "" :
                    OpcoesProducao.opcao(OpcoesProducao.STATUS, registro.getStatusProcesso());
            int indice = switch (status) {
                case "Em andamento" -> 0;
                case "Concluído" -> 1;
                case "Interrompido" -> 2;
                default -> 3;
            };
            contagens.computeIfAbsent(semana, n -> new int[4])[indice]++;
            total[indice]++;
            boolean integrado = integrados.contains(par);
            if (integrado) {
                totalIntegrados[indice]++;
                integracaoSemanal.merge(semana, 1, Integer::sum);
            }
            if (indice == 2) {
                String motivo = rotulo(registro.getMotivoInterrupcao(), "Motivo não informado");
                String etapa = rotulo(registro.getEtapa(), "Etapa não informada");
                causas.merge(motivo, 1, Integer::sum);
                porEtapaInterrompida.merge(etapa, 1, Integer::sum);
                interrupcoes.add(new Interrupcao(registro.getId(), entrada.getKey(), lote.lote(),
                        lote.descricaoProduto(), etapa, motivo, registro.getDataExibicao(),
                        registro.getValidadoEm() != null, integrado));
            }
            if (lote.maquina() != null && !lote.maquina().isBlank() && !"-".equals(lote.maquina()))
                maquinas.merge(lote.maquina(), 1, Integer::sum);
        }

        // Gera também as semanas sem OPs, inclusive a semana corrente.
        LocalDate primeiroDia = inicio != null && inicio.isAfter(SemanaProjeto.INICIO) ? inicio : SemanaProjeto.INICIO;
        LocalDate ultimoDia = fim != null && fim.isBefore(hoje) ? fim : hoje;
        var semanas = new ArrayList<Semana>();
        if (!primeiroDia.isAfter(ultimoDia)) {
            for (int n = SemanaProjeto.numero(primeiroDia); n <= SemanaProjeto.numero(ultimoDia); n++) {
                int[] c = contagens.getOrDefault(n, new int[4]);
                semanas.add(new Semana(n, SemanaProjeto.segunda(n).format(DATA_BR),
                        SemanaProjeto.segunda(n).plusDays(6).format(DATA_BR), c[0], c[1], c[2], c[3],
                        integracaoSemanal.getOrDefault(n, 0), !integrados.isEmpty()));
            }
        }
        var integracao = new Integracao(Arrays.stream(total).sum(), totalIntegrados[0],
                totalIntegrados[1], totalIntegrados[2], totalIntegrados[3], !integrados.isEmpty());
        interrupcoes.sort(Comparator.comparing(Interrupcao::validado)
                .thenComparing(Interrupcao::data, Comparator.reverseOrder()).thenComparing(Interrupcao::op));
        return new Resumo(List.copyOf(semanas), total[0], total[1], total[2], total[3], causas, maquinas, integracao,
                ultimaProducao, porEtapaInterrompida, List.copyOf(interrupcoes));
    }
    private static String chave(String valor) {
        return valor == null ? "" : valor.strip().toUpperCase(Locale.ROOT);
    }
    private static String rotulo(String valor, String padrao) {
        return valor == null || valor.isBlank() || "-".equals(valor.strip()) ? padrao : valor.strip();
    }

    private record ChaveOpLote(String op, String lote) {}

    public record ProducaoReal(String lote, String codigoProduto, String descricaoProduto, LocalDate data,
                              String situacao, String causa, String maquina) {}
    public record Semana(int numero, String de, String ate, int andamento, int concluidos,
                         int interrompidos, int semStatus, int integradas, boolean baseDisponivel) {
        public Semana(int numero, String de, String ate, int andamento, int concluidos, int interrompidos, int semStatus) {
            this(numero, de, ate, andamento, concluidos, interrompidos, semStatus, 0, false);
        }
        public int acompanhadas() { return andamento + concluidos + interrompidos; }
        public Double percentualIntegracao() { return total() == 0 || !baseDisponivel ? null : percentual(integradas, total()); }
        public String taxaIntegracao() { return baseDisponivel ? formatarPercentual(integradas, total()) : "—"; }
        public String taxaAcompanhamento() { return formatarPercentual(acompanhadas(), total()); }
        public String conclusaoEntreAcompanhadas() { return formatarPercentual(concluidos, acompanhadas()); }
        public int total() { return andamento + concluidos + interrompidos + semStatus; }
        public double taxa() { return total() == 0 ? 0 : 100.0 * concluidos / total(); }
        public String percentualFinalizados() {
            return total() == 0 ? "—" : String.format(Locale.forLanguageTag("pt-BR"), "%.1f%%", taxa());
        }
    }
    public record Resumo(List<Semana> semanas, int andamento, int concluidos, int interrompidos, int semStatus,
                         Map<String, Integer> causas, Map<String, Integer> maquinas, Integracao integracao,
                         LocalDate ultimaProducao, Map<String, Integer> etapasInterrompidas,
                         List<Interrupcao> interrupcoes) {
        public int total() { return andamento + concluidos + interrompidos + semStatus; }
        public int acompanhadas() { return andamento + concluidos + interrompidos; }
        public String taxaAcompanhamento() { return formatarPercentual(acompanhadas(), total()); }
        public String conclusaoEntreAcompanhadas() { return formatarPercentual(concluidos, acompanhadas()); }
        public long interrupcoesValidadas() { return interrupcoes.stream().filter(Interrupcao::validado).count(); }
        public long interrupcoesPendentes() { return interrupcoes.size() - interrupcoesValidadas(); }
    }
    public record Interrupcao(Long id, String op, String lote, String produto, String etapa,
                              String motivo, LocalDate data, boolean validado, boolean integrado) {}

    public record Integracao(int produzidas, int andamento, int concluidos, int interrompidos,
                             int semStatus, boolean baseDisponivel) {
        public int total() { return andamento + concluidos + interrompidos + semStatus; }
        public int naoLocalizadas() { return produzidas - total(); }
        public int acompanhadas() { return andamento + concluidos + interrompidos; }
        public String taxaIntegracao() {
            return !baseDisponivel ? "—" : formatarPercentual(total(), produzidas);
        }
        public String taxaConclusao() { return formatarPercentual(concluidos, total()); }
        public double cobertura() { return percentual(total(), produzidas); }
        public double fimConcluidos() { return percentual(concluidos, total()); }
        public double fimInterrompidos() { return percentual(concluidos + interrompidos, total()); }
        public double fimAndamento() { return percentual(concluidos + interrompidos + andamento, total()); }
        public List<Fatia> distribuicao() {
            return List.of(fatia("Concluídas", "concluido", concluidos),
                    fatia("Interrompidas", "interrompido", interrompidos),
                    fatia("Em andamento", "andamento", andamento),
                    fatia("Sem atualização válida", "sem-status", semStatus));
        }
        private Fatia fatia(String rotulo, String classe, int quantidade) {
            return new Fatia(rotulo, classe, quantidade, formatarPercentual(quantidade, total()));
        }
    }

    public record Fatia(String rotulo, String classe, int quantidade, String percentual) {}
    private static double percentual(int numerador, int denominador) {
        return denominador == 0 ? 0.0 : 100.0 * numerador / denominador;
    }
    private static String formatarPercentual(int numerador, int denominador) {
        return denominador == 0 ? "—" :
                String.format(Locale.forLanguageTag("pt-BR"), "%.1f%%", percentual(numerador, denominador));
    }
}
