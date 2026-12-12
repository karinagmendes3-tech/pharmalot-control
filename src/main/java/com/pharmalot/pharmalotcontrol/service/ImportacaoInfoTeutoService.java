package com.pharmalot.pharmalotcontrol.service;

import com.pharmalot.pharmalotcontrol.model.ImplantacaoSemanal;
import com.pharmalot.pharmalotcontrol.model.ProducaoInfoTeuto;
import com.pharmalot.pharmalotcontrol.repository.ImplantacaoSemanalRepository;
import com.pharmalot.pharmalotcontrol.repository.ProducaoInfoTeutoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class ImportacaoInfoTeutoService {
    private static final String ABA_OP = "OP";
    private static final String ABA_AVALIACAO = "Relação de Lotes produzidos";
    private static final String ABA_IMPLANTACAO = "BD 2";
    private static final Pattern SEMANA = Pattern.compile("([1-9][0-9]*)[ªº]?\\s+Semana",
            Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(java.time.format.ResolverStyle.STRICT);
    private final ProducaoInfoTeutoRepository producoes;
    private final AuditoriaService auditoria;
    private final ImplantacaoSemanalRepository implantacao;

    public ImportacaoInfoTeutoService(ProducaoInfoTeutoRepository producoes, AuditoriaService auditoria,
                                      ImplantacaoSemanalRepository implantacao) {
        this.producoes = producoes;
        this.auditoria = auditoria;
        this.implantacao = implantacao;
    }

    @Transactional(rollbackFor = IOException.class, isolation = Isolation.SERIALIZABLE)
    public Resultado importar(MultipartFile arquivo, String usuario) throws IOException {
        var ordens = new LinkedHashMap<String, ProducaoInfoTeuto>();
        var avaliacoes = new LinkedHashMap<String, Avaliacao>();
        var semanas = new LinkedHashMap<Integer, ImplantacaoSemanal>();
        var contagem = new Contagem();
        var lidas = LeitorXlsx.ler(arquivo, Map.of(
                ABA_OP, new LeitorXlsx.Folha(9, linha -> lerOrdem(linha, ordens, contagem)),
                ABA_AVALIACAO, new LeitorXlsx.Folha(17, linha -> lerAvaliacao(linha, avaliacoes)),
                ABA_IMPLANTACAO, new LeitorXlsx.Folha(20, linha -> lerImplantacao(linha, semanas))));
        if (!lidas.contains(ABA_OP) || ordens.isEmpty()) {
            throw new IllegalArgumentException("A aba OP não contém ordens válidas do InfoTeuto.");
        }

        var anteriores = new LinkedHashMap<String, ProducaoInfoTeuto>();
        producoes.findAll().forEach(op -> anteriores.put(op.getNumeroOp(), op));
        int avaliadas = 0;
        for (var ordem : ordens.values()) {
            var avaliacao = avaliacoes.get(ordem.getNumeroOp());
            var anterior = anteriores.get(ordem.getNumeroOp());
            if (avaliacao != null && (avaliacao.lote().isBlank() || ordem.getLote().equalsIgnoreCase(avaliacao.lote()))) {
                ordem.avaliar(avaliacao.situacao(), avaliacao.causa(), avaliacao.maquina());
                avaliadas++;
            } else if (anterior != null && ordem.getLote().equalsIgnoreCase(anterior.getLote())) {
                ordem.avaliar(anterior.getSituacao(), anterior.getCausa(), anterior.getMaquina());
            }
        }
        producoes.saveAll(ordens.values());
        if (!semanas.isEmpty()) {
            implantacao.saveAll(semanas.values());
        }
        auditoria.registrar(usuario, "InfoTeuto importado", "%d OPs · %d avaliações · %d semanas de implantação"
                .formatted(ordens.size(), avaliadas, semanas.size()));
        return new Resultado(ordens.size(), avaliadas, contagem.ignoradas, semanas.size());
    }

    private static void lerOrdem(LeitorXlsx.LinhaExcel linha, Map<String, ProducaoInfoTeuto> ordens,
                                 Contagem contagem) {
        if (linha.numero() == 1) {
            validar(linha, ABA_OP, Map.of(1, "Item", 2, "Descrição", 3, "Lote", 4, "Data", 8, "Ref"));
            return;
        }
        String codigo = linha.texto(1);
        String lote = linha.texto(3);
        String data = linha.texto(4);
        if (codigo.isEmpty() && lote.isEmpty() && data.isEmpty()) {
            return;
        }
        String op = chave(linha.texto(8));
        if (op.isBlank() || lote.isBlank() || data.isBlank()) {
            contagem.ignoradas++;
            return;
        }
        LocalDate dia = dataReal(data, linha.numero());
        var novo = new ProducaoInfoTeuto(op, codigo, linha.texto(2), lote, dia);
        ordens.merge(op, novo, (anterior, atual) -> {
            if (!anterior.getLote().equalsIgnoreCase(atual.getLote())) {
                throw new IllegalArgumentException("A OP " + op + " tem mais de um lote na aba OP.");
            }
            return atual.getDataProducao().isBefore(anterior.getDataProducao()) ? atual : anterior;
        });
    }

    private static void lerAvaliacao(LeitorXlsx.LinhaExcel linha, Map<String, Avaliacao> avaliacoes) {
        if (linha.numero() == 1) {
            validar(linha, ABA_AVALIACAO, Map.of(3, "OP", 6, "Lote", 8, "Processo",
                    10, "Subprocesso", 16, "Maquina"));
            return;
        }
        String numero = chave(linha.texto(3));
        String situacao = chave(linha.texto(8));
        if (!numero.isBlank() && !situacao.isBlank() && !"-".equals(situacao)) {
            avaliacoes.put(numero, new Avaliacao(linha.texto(6), situacao, linha.texto(10), linha.texto(16)));
        }
    }

    private static void lerImplantacao(LeitorXlsx.LinhaExcel linha, Map<Integer, ImplantacaoSemanal> semanas) {
        if (linha.numero() <= 3) {
            if (linha.numero() == 3) {
                validar(linha, ABA_IMPLANTACAO, Map.of(15, "Máquinas implementadas", 16, "OPCENTER",
                        17, "PAPEL", 18, "Total geral", 19, "Máquinas implementadas"));
            }
            return;
        }

        var rotulo = SEMANA.matcher(linha.texto(14));
        if (!rotulo.matches()) {
            return;
        }
        int numero = Integer.parseInt(rotulo.group(1));
        int maquinas;
        int opcenter;
        int papel;
        int percentual;
        try {
            maquinas = numeroDaCelula(linha.texto(15)).intValueExact();
            opcenter = numeroDaCelula(linha.texto(16)).intValueExact();
            papel = numeroDaCelula(linha.texto(17)).intValueExact();
            int total = numeroDaCelula(linha.texto(18)).intValueExact();
            percentual = percentualMaquinas(linha.texto(19));
            if (maquinas < 0 || opcenter < 0 || papel < 0 || total != Math.addExact(opcenter, papel)) {
                throw new ArithmeticException();
            }
        } catch (ArithmeticException | NumberFormatException e) {
            throw new IllegalArgumentException("Na aba BD 2, confira os totais e o percentual da Semana " + numero + ".", e);
        }
        if (semanas.putIfAbsent(numero, new ImplantacaoSemanal(numero, maquinas, opcenter, papel, percentual)) != null) {
            throw new IllegalArgumentException("A Semana " + numero + " aparece duas vezes na aba BD 2.");
        }
    }

    private static BigDecimal numeroDaCelula(String valor) {
        return new BigDecimal(valor.strip().replace(',', '.'));
    }

    private static int percentualMaquinas(String valor) {
        boolean formatado = valor.endsWith("%");
        BigDecimal proporcao = numeroDaCelula(formatado ? valor.substring(0, valor.length() - 1) : valor);
        BigDecimal percentual = formatado ? proporcao : proporcao.movePointRight(2);
        if (percentual.signum() < 0 || percentual.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new ArithmeticException();
        }
        return percentual.setScale(0, RoundingMode.HALF_UP).intValueExact();
    }

    private static void validar(LeitorXlsx.LinhaExcel linha, String aba, Map<Integer, String> colunas) {
        for (var coluna : colunas.entrySet()) {
            if (!coluna.getValue().equalsIgnoreCase(linha.texto(coluna.getKey()))) {
                throw new IllegalArgumentException("Na aba " + aba + ", a coluna " + (coluna.getKey() + 1)
                        + " deve ter o título " + coluna.getValue() + ".");
            }
        }
    }

    private static LocalDate dataReal(String valor, int linha) {
        try {
            return valor.contains("T") ? LocalDateTime.parse(valor).toLocalDate()
                    : LocalDate.parse(valor, valor.contains("/") ? DATA_BR : DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Data inválida na coluna E da aba OP, linha " + linha + ".", e);
        }
    }

    private static String chave(String valor) {
        return valor.strip().toUpperCase(Locale.ROOT);
    }

    private static final class Contagem {
        private int ignoradas;
    }

    public record Resultado(int ops, int avaliacoes, int ignoradas, int semanasImplantacao) {}
    private record Avaliacao(String lote, String situacao, String causa, String maquina) {}
}
