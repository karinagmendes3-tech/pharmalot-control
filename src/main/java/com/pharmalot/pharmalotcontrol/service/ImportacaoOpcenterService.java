package com.pharmalot.pharmalotcontrol.service;

import com.pharmalot.pharmalotcontrol.model.OpBase;
import com.pharmalot.pharmalotcontrol.model.OpcenterEtapa;
import com.pharmalot.pharmalotcontrol.repository.OpBaseRepository;
import com.pharmalot.pharmalotcontrol.repository.OpcenterEtapaRepository;
import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.BiConsumer;

@Service
public class ImportacaoOpcenterService {
    private static final List<String> COLUNAS_COMUNS = List.of(
            "Número OP", "Status OP", "Produto", "Descrição do Produto", "Lote", "Data/Hora Criação");
    private static final List<String> COLUNAS_PERIODO = List.of(
            "PI Associada", "Versão da PI", "Qtde Desvios", "Qtde Comentarios");
    private static final List<String> COLUNAS_ETAPA = List.of("Processo Atual", "Status Processo", "Qtd.Desvios");
    private static final List<DateTimeFormatter> FORMATOS_DATA = List.of(
            DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss"),
            DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm"));

    private final OpBaseRepository opBase;
    private final OpcenterEtapaRepository etapas;

    public ImportacaoOpcenterService(OpBaseRepository opBase, OpcenterEtapaRepository etapas) {
        this.opBase = opBase;
        this.etapas = etapas;
    }

    @Transactional(rollbackFor = IOException.class, isolation = Isolation.SERIALIZABLE)
    public Resultado importar(MultipartFile periodo, MultipartFile porEtapa) throws IOException {
        var ordens = new TreeMap<String, LinhaPeriodo>();
        var processos = new LinkedHashMap<ChaveEtapa, OpcenterEtapa>();

        ler(periodo, "Período", COLUNAS_PERIODO, (linha, fmt) -> {
            String op = chave(fmt, linha);
            var registro = new LinhaPeriodo(
                    op, texto(fmt, linha, 1), texto(fmt, linha, 2), texto(fmt, linha, 3),
                    texto(fmt, linha, 4), data(linha, fmt), texto(fmt, linha, 6),
                    inteiro(fmt, linha, 8), inteiro(fmt, linha, 9));
            ordens.merge(op, registro, ImportacaoOpcenterService::preferir);
        });

        ler(porEtapa, "Etapa", COLUNAS_ETAPA, (linha, fmt) -> {
            String op = chave(fmt, linha);
            String lote = texto(fmt, linha, 4);
            String etapa = texto(fmt, linha, 6);
            String status = texto(fmt, linha, 7);
            if (etapa.isBlank() || status.isBlank()) {
                throw new IllegalArgumentException("Etapa ou status ausente na linha " + (linha.getRowNum() + 1));
            }
            int desvios = inteiro(fmt, linha, 8);
            var chave = new ChaveEtapa(op, etapa.toUpperCase(Locale.ROOT), status.toUpperCase(Locale.ROOT));
            processos.merge(chave, new OpcenterEtapa(op, lote, etapa, status, desvios),
                    (anterior, atual) -> atual.getDesvios() > anterior.getDesvios() ? atual : anterior);
        });

        if (ordens.isEmpty()) {
            throw new IllegalArgumentException("O relatório por Período não contém OPs.");
        }

        var existentes = new HashMap<String, OpBase>();
        for (OpBase ordem : opBase.findAll()) {
            existentes.put(ordem.getOp().strip().toUpperCase(Locale.ROOT), ordem);
        }
        var agora = LocalDateTime.now();
        var atualizadas = new ArrayList<OpBase>();
        for (LinhaPeriodo origem : ordens.values()) {
            OpBase destino = existentes.getOrDefault(origem.op(), new OpBase());
            if (destino.getId() == null) {
                destino.setOp(origem.op());
            }
            destino.setStatusOp(origem.status());
            destino.setProduto(origem.produto());
            destino.setDescricaoProduto(origem.descricao());
            destino.setLote(origem.lote());
            destino.setDataHoraCriacao(origem.criacao());
            destino.setQuantidadeDesvios(origem.desvios());
            destino.setPiAssociada(origem.pi());
            destino.setQuantidadeComentarios(origem.comentarios());
            destino.setDataImportacao(agora);
            atualizadas.add(destino);
        }

        opBase.saveAll(atualizadas);
        // O arquivo por Etapa é uma fotografia. Etapas ausentes na nova exportação deixam a fila.
        etapas.deleteAllInBatch();
        etapas.saveAll(processos.values());
        return new Resultado(ordens.size(), processos.size());
    }

    private static LinhaPeriodo preferir(LinhaPeriodo anterior, LinhaPeriodo atual) {
        // Linhas auxiliares Reconciliado sem PI podem coexistir com a OP produtiva.
        boolean complementarAnterior = anterior.complementar();
        boolean complementarAtual = atual.complementar();
        if (complementarAnterior != complementarAtual) {
            return complementarAnterior ? atual : anterior;
        }
        return Comparator.nullsFirst(Comparator.<LocalDateTime>naturalOrder())
                .compare(atual.criacao(), anterior.criacao()) >= 0 ? atual : anterior;
    }

    private static void ler(MultipartFile arquivo, String tipo, List<String> adicionais,
                            BiConsumer<Row, DataFormatter> consumir) throws IOException {
        try (var entrada = arquivo.getInputStream(); var pasta = WorkbookFactory.create(entrada)) {
            var planilha = pasta.getSheetAt(0);
            var fmt = new DataFormatter(Locale.ROOT);
            var esperadas = new ArrayList<>(COLUNAS_COMUNS);
            esperadas.addAll(adicionais);
            var cabecalho = planilha.getRow(0);
            for (int i = 0; i < esperadas.size(); i++) {
                if (cabecalho == null || !esperadas.get(i).equalsIgnoreCase(texto(fmt, cabecalho, i))) {
                    throw new IllegalArgumentException("Cabeçalho inválido no relatório por " + tipo
                            + ". Coluna " + (i + 1) + " esperada: " + esperadas.get(i));
                }
            }
            for (int i = 1; i <= planilha.getLastRowNum(); i++) {
                var linha = planilha.getRow(i);
                if (linha != null && !texto(fmt, linha, 0).isBlank()) {
                    consumir.accept(linha, fmt);
                }
            }
        }
    }

    private static String texto(DataFormatter fmt, Row linha, int coluna) {
        return fmt.formatCellValue(linha.getCell(coluna)).strip();
    }

    private static String chave(DataFormatter fmt, Row linha) {
        return texto(fmt, linha, 0).toUpperCase(Locale.ROOT);
    }

    private static int inteiro(DataFormatter fmt, Row linha, int coluna) {
        String valor = texto(fmt, linha, coluna);
        if (valor.isEmpty()) {
            return 0;
        }
        try {
            int numero = new java.math.BigDecimal(valor.replace(',', '.')).intValueExact();
            if (numero >= 0) {
                return numero;
            }
        } catch (ArithmeticException | NumberFormatException ignored) {
        }
        throw new IllegalArgumentException("Valor inteiro inválido na linha " + (linha.getRowNum() + 1)
                + ", coluna " + (coluna + 1));
    }

    private static LocalDateTime data(Row linha, DataFormatter fmt) {
        Cell celula = linha.getCell(5);
        if (celula != null && celula.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(celula)) {
            return celula.getLocalDateTimeCellValue();
        }
        String valor = texto(fmt, linha, 5);
        if (valor.isBlank()) {
            return null;
        }
        for (var formato : FORMATOS_DATA) {
            try {
                return LocalDateTime.parse(valor, formato);
            } catch (DateTimeParseException ignored) {
            }
        }
        throw new IllegalArgumentException("Data de criação inválida na linha " + (linha.getRowNum() + 1));
    }

    public record Resultado(int ops, int etapas) {}
    private record ChaveEtapa(String op, String etapa, String status) {}
    private record LinhaPeriodo(String op, String status, String produto, String descricao, String lote,
                                LocalDateTime criacao, String pi, int desvios, int comentarios) {
        boolean complementar() {
            return pi.isBlank() && status.equalsIgnoreCase("Reconciliado");
        }
    }
}
