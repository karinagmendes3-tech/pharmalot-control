package com.pharmalot.pharmalotcontrol.service;

import com.pharmalot.pharmalotcontrol.model.HistoricoProducao;
import com.pharmalot.pharmalotcontrol.model.SemanaProjeto;
import com.pharmalot.pharmalotcontrol.repository.ProducaoInfoTeutoRepository;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Predicate;

@Service
public class IndicadoresProjetoService {
    private static final String SEM_AVALIACAO = "Sem avaliação";
    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final ProducaoInfoTeutoRepository infoTeuto;

    public IndicadoresProjetoService(ProducaoInfoTeutoRepository infoTeuto) {
        this.infoTeuto = infoTeuto;
    }

    public Resumo resumir(List<HistoricoProducao> historico, LocalDate inicio, LocalDate fim,
                          Predicate<ProducaoReal> corresponde) {
        var porOp = new LinkedHashMap<String, ProducaoReal>();
        // O histórico chega do mais recente ao mais antigo. Uma nova data corrige a semana da OP.
        for (var registro : historico) {
            if (registro.getDataProducao() != null && !chave(registro.getLoteNaAtualizacao()).isEmpty()) {
                String op = chave(registro.getOrdemProducao().getNumeroOp());
                porOp.putIfAbsent(op, new ProducaoReal(registro.getLoteNaAtualizacao(),
                        registro.getCodigoProdutoNaAtualizacao(), registro.getProdutoNaAtualizacao(),
                        registro.getDataProducao(), null, null, null));
            }
        }

        for (var base : infoTeuto.findAll()) {
            var dados = new ProducaoReal(base.getLote(), base.getCodigoProduto(), base.getDescricaoProduto(),
                    base.getDataProducao(), base.getSituacao(), base.getCausa(), base.getMaquina());
            porOp.merge(chave(base.getNumeroOp()), dados, ProducaoReal::comAvaliacao);
        }

        var porSemana = new TreeMap<Integer, Map<ChaveLote, ProducaoReal>>();
        for (var lote : porOp.values()) {
            Integer semana = SemanaProjeto.numero(lote.data());
            if (semana != null && (inicio == null || !lote.data().isBefore(inicio))
                    && (fim == null || !lote.data().isAfter(fim)) && corresponde.test(lote)) {
                var chave = new ChaveLote(chave(lote.codigoProduto()), chave(lote.lote()));
                porSemana.computeIfAbsent(semana, n -> new LinkedHashMap<>())
                        .merge(chave, lote, (primeiro, atual) ->
                                primeiro.situacao() == null ? atual : primeiro);
            }
        }

        var situacoes = new TreeMap<String, Integer>();
        var causas = new TreeMap<String, Integer>();
        var maquinas = new TreeMap<String, Integer>();
        var semanas = porSemana.entrySet().stream().map(grupo -> {
            int finalizados = 0;
            int outros = 0;
            int semAvaliacao = 0;
            for (var lote : grupo.getValue().values()) {
                String situacao = lote.situacao();
                situacoes.merge(Objects.requireNonNullElse(situacao, SEM_AVALIACAO), 1, Integer::sum);
                if (situacao == null) {
                    semAvaliacao++;
                } else if ("FINALIZADO".equalsIgnoreCase(situacao)) {
                    finalizados++;
                } else {
                    outros++;
                    somar(causas, lote.causa());
                }
                somar(maquinas, lote.maquina());
            }
            int n = grupo.getKey();
            return new Semana(n, SemanaProjeto.segunda(n).format(DATA_BR),
                    SemanaProjeto.segunda(n).plusDays(6).format(DATA_BR), finalizados, outros, semAvaliacao);
        }).toList();

        return new Resumo(semanas, situacoes, causas, maquinas);
    }

    private static void somar(Map<String, Integer> contagem, String valor) {
        if (valor != null && !valor.isBlank() && !"-".equals(valor)) {
            contagem.merge(valor.strip(), 1, Integer::sum);
        }
    }

    private static String chave(String valor) {
        return valor == null ? "" : valor.strip().toUpperCase(Locale.ROOT);
    }

    private record ChaveLote(String produto, String lote) {}

    public record ProducaoReal(String lote, String codigoProduto, String descricaoProduto, LocalDate data,
                               String situacao, String causa, String maquina) {
        private ProducaoReal comAvaliacao(ProducaoReal base) {
            boolean mesmoLote = chave(lote).equals(chave(base.lote));
            return new ProducaoReal(lote, codigoProduto, descricaoProduto, data,
                    mesmoLote ? base.situacao : null, mesmoLote ? base.causa : null,
                    mesmoLote ? base.maquina : null);
        }
    }

    public record Semana(int numero, String de, String ate, int finalizados, int demais, int semAvaliacao) {
        public int total() { return finalizados + demais + semAvaliacao; }
        public String percentualFinalizados() {
            int avaliados = finalizados + demais;
            return avaliados == 0 ? "—" : String.format(Locale.forLanguageTag("pt-BR"), "%.1f%%",
                    100.0 * finalizados / avaliados);
        }
    }

    public record Resumo(List<Semana> semanas, Map<String, Integer> situacoes,
                         Map<String, Integer> causas, Map<String, Integer> maquinas) {}
}
