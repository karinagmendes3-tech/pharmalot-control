package com.pharmalot.pharmalotcontrol.service;

import com.pharmalot.pharmalotcontrol.model.OpBase;
import com.pharmalot.pharmalotcontrol.model.OpcenterEtapa;
import com.pharmalot.pharmalotcontrol.repository.OpBaseRepository;
import com.pharmalot.pharmalotcontrol.repository.OpcenterEtapaRepository;
import org.apache.poi.openxml4j.exceptions.OpenXML4JException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.Consumer;

@Service
public class ImportacaoOpcenterService {
    private static final List<String> COLUNAS_COMUNS = List.of(
            "Número OP", "Status OP", "Produto", "Descrição do Produto", "Lote", "Data/Hora Criação");
    private static final List<String> COLUNAS_PERIODO = List.of(
            "PI Associada", "Versão da PI", "Qtde Desvios", "Qtde Comentarios");
    private static final List<String> COLUNAS_ETAPA = List.of("Processo Atual", "Status Processo", "Qtd.Desvios");
    private static final List<DateTimeFormatter> FORMATOS_DATA = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE_TIME,
            DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss"),
            DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm"));

    private final OpBaseRepository opBase;
    private final OpcenterEtapaRepository etapas;
    private final AuditoriaService auditoria;

    public ImportacaoOpcenterService(OpBaseRepository opBase, OpcenterEtapaRepository etapas, AuditoriaService auditoria) {
        this.opBase = opBase;
        this.etapas = etapas;
        this.auditoria = auditoria;
    }

    @Transactional(rollbackFor = IOException.class, isolation = Isolation.SERIALIZABLE)
    public Resultado importar(MultipartFile periodo, MultipartFile porEtapa, String usuario) throws IOException {
        var ordens = new TreeMap<String, LinhaPeriodo>();
        var processos = new LinkedHashMap<ChaveEtapa, OpcenterEtapa>();

        ler(periodo, "Período", COLUNAS_PERIODO, linha -> {
            String op = chave(linha);
            var registro = new LinhaPeriodo(
                    op, linha.texto(1), linha.texto(2), linha.texto(3),
                    linha.texto(4), data(linha), linha.texto(6),
                    inteiro(linha, 8), inteiro(linha, 9));
            ordens.merge(op, registro, ImportacaoOpcenterService::preferir);
        });

        ler(porEtapa, "Etapa", COLUNAS_ETAPA, linha -> {
            String op = chave(linha);
            String lote = linha.texto(4);
            String etapa = linha.texto(6);
            String status = linha.texto(7);
            if (etapa.isBlank() || status.isBlank()) {
                throw new IllegalArgumentException("Etapa ou status ausente na linha " + linha.numero());
            }
            int desvios = inteiro(linha, 8);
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
        auditoria.registrar(usuario, "Planilhas importadas",
                "%d OPs · %d registros de processo".formatted(ordens.size(), processos.size()));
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
                            Consumer<LinhaExcel> consumir) throws IOException {
        var esperadas = new ArrayList<>(COLUNAS_COMUNS);
        esperadas.addAll(adicionais);
        var temporario = Files.createTempFile("opcenter-", ".xlsx");
        try {
            try (var entrada = arquivo.getInputStream()) {
                Files.copy(entrada, temporario, StandardCopyOption.REPLACE_EXISTING);
            }
            try (var pasta = OPCPackage.open(temporario.toFile(), PackageAccess.READ)) {
                var leitor = new XSSFReader(pasta);
                var planilhas = leitor.getSheetsData();
                if (!planilhas.hasNext()) {
                    throw new IllegalArgumentException("Relatório por " + tipo + " sem planilha.");
                }

                boolean data1904;
                try (var metadados = leitor.getWorkbookData()) {
                    var propriedades = XMLHelper.newDocumentBuilder().parse(metadados)
                            .getElementsByTagNameNS("*", "workbookPr").item(0);
                    var atributo = propriedades == null ? null : propriedades.getAttributes().getNamedItem("date1904");
                    data1904 = atributo != null && Set.of("1", "true").contains(atributo.getNodeValue());
                }

                var linhas = new LeitorDeLinhas(tipo, esperadas, consumir);
                var parser = XMLHelper.newXMLReader();
                parser.setContentHandler(new XSSFSheetXMLHandler(
                        leitor.getStylesTable(), new ReadOnlySharedStringsTable(pasta), linhas,
                        new FormatoOpcenter(data1904), false));
                try (var planilha = planilhas.next()) {
                    parser.parse(new InputSource(planilha));
                }
                linhas.validarCabecalhoPresente();
            }
        } catch (OpenXML4JException | SAXException | ParserConfigurationException e) {
            throw new IOException("Não foi possível ler o XLSX por " + tipo + ".", e);
        } finally {
            Files.deleteIfExists(temporario);
        }
    }

    private static String chave(LinhaExcel linha) {
        return linha.texto(0).toUpperCase(Locale.ROOT);
    }

    private static int inteiro(LinhaExcel linha, int coluna) {
        String valor = linha.texto(coluna);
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
        throw new IllegalArgumentException("Valor inteiro inválido na linha " + linha.numero()
                + ", coluna " + (coluna + 1));
    }

    private static LocalDateTime data(LinhaExcel linha) {
        String valor = linha.texto(5);
        if (valor.isBlank()) {
            return null;
        }
        for (var formato : FORMATOS_DATA) {
            try {
                return LocalDateTime.parse(valor, formato);
            } catch (DateTimeParseException ignored) {
            }
        }
        throw new IllegalArgumentException("Data de criação inválida na linha " + linha.numero());
    }

    private static final class FormatoOpcenter extends DataFormatter {
        private final boolean data1904;

        FormatoOpcenter(boolean data1904) {
            super(Locale.ROOT);
            this.data1904 = data1904;
        }

        @Override
        public String formatRawCellContents(double valor, int indice, String formato) {
            if (DateUtil.isADateFormat(indice, formato) && DateUtil.isValidExcelDate(valor)) {
                return DateUtil.getLocalDateTime(valor, data1904).toString();
            }
            return super.formatRawCellContents(valor, indice, formato, data1904);
        }
    }

    private record LinhaExcel(int numero, String[] colunas) {
        String texto(int coluna) {
            return Objects.requireNonNullElse(colunas[coluna], "").strip();
        }
    }

    private static final class LeitorDeLinhas implements XSSFSheetXMLHandler.SheetContentsHandler {
        private final String tipo;
        private final List<String> esperadas;
        private final Consumer<LinhaExcel> consumir;
        private LinhaExcel linha;
        private boolean cabecalhoLido;

        LeitorDeLinhas(String tipo, List<String> esperadas, Consumer<LinhaExcel> consumir) {
            this.tipo = tipo;
            this.esperadas = esperadas;
            this.consumir = consumir;
        }

        @Override
        public void startRow(int indice) {
            linha = new LinhaExcel(indice + 1, new String[esperadas.size()]);
        }

        @Override
        public void cell(String referencia, String valor, XSSFComment comentario) {
            int coluna = new CellReference(referencia).getCol();
            if (coluna < esperadas.size()) {
                linha.colunas()[coluna] = valor;
            }
        }

        @Override
        public void endRow(int indice) {
            if (indice == 0) {
                for (int coluna = 0; coluna < esperadas.size(); coluna++) {
                    if (!esperadas.get(coluna).equalsIgnoreCase(linha.texto(coluna))) {
                        throw new IllegalArgumentException("Cabeçalho inválido no relatório por " + tipo
                                + ". Coluna " + (coluna + 1) + " esperada: " + esperadas.get(coluna));
                    }
                }
                cabecalhoLido = true;
                return;
            }
            validarCabecalhoPresente();
            if (!linha.texto(0).isBlank()) {
                consumir.accept(linha);
            }
        }

        void validarCabecalhoPresente() {
            if (!cabecalhoLido) {
                throw new IllegalArgumentException("Cabeçalho ausente no relatório por " + tipo + ".");
            }
        }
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
