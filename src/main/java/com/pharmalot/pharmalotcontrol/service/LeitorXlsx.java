package com.pharmalot.pharmalotcontrol.service;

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
import org.springframework.web.multipart.MultipartFile;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

final class LeitorXlsx {
    private LeitorXlsx() {
    }

    static void ler(MultipartFile arquivo, Map<String, Folha> solicitadas) throws IOException {
        ler(arquivo, solicitadas, null);
    }

    static void ler(MultipartFile arquivo, Map<String, Folha> solicitadas, Folha alternativaSeUnica) throws IOException {
        var temporario = Files.createTempFile("producao-", ".xlsx");
        try {
            try (var entrada = arquivo.getInputStream()) {
                Files.copy(entrada, temporario, StandardCopyOption.REPLACE_EXISTING);
            }
            try (var pasta = OPCPackage.open(temporario.toFile(), PackageAccess.READ)) {
                var leitor = new XSSFReader(pasta);
                var planilhas = (XSSFReader.SheetIterator) leitor.getSheetsData();
                boolean data1904;
                boolean abaUnica;
                try (var metadados = leitor.getWorkbookData()) {
                    var documento = XMLHelper.newDocumentBuilder().parse(metadados);
                    abaUnica = documento.getElementsByTagNameNS("*", "sheet").getLength() == 1;
                    var propriedades = documento.getElementsByTagNameNS("*", "workbookPr").item(0);
                    var atributo = propriedades == null ? null : propriedades.getAttributes().getNamedItem("date1904");
                    data1904 = atributo != null && Set.of("1", "true").contains(atributo.getNodeValue());
                }

                var lidas = new HashSet<String>();
                var strings = new ReadOnlySharedStringsTable(pasta);
                var estilos = leitor.getStylesTable();
                while (planilhas.hasNext() && lidas.size() < solicitadas.size()) {
                    try (var planilha = planilhas.next()) {
                        String nome = solicitadas.containsKey("") ? "" : planilhas.getSheetName();
                        Folha folha = solicitadas.get(nome);
                        if (folha == null && abaUnica) {
                            folha = alternativaSeUnica;
                        }
                        if (folha == null) {
                            continue;
                        }
                        var linhas = new LeitorDeLinhas(folha);
                        var parser = XMLHelper.newXMLReader();
                        parser.setContentHandler(new XSSFSheetXMLHandler(estilos, strings, linhas,
                                new FormatoExcel(data1904), false));
                        parser.parse(new InputSource(planilha));
                        linhas.validarCabecalhoPresente();
                        lidas.add(nome);
                    }
                }
                if (solicitadas.containsKey("") && lidas.isEmpty()) {
                    throw new IllegalArgumentException("O arquivo XLSX não contém planilha.");
                }
            }
        } catch (OpenXML4JException | SAXException | ParserConfigurationException e) {
            throw new IOException("Não foi possível ler o arquivo XLSX.", e);
        } finally {
            Files.deleteIfExists(temporario);
        }
    }

    record Folha(int colunas, Consumer<LinhaExcel> consumir) {}

    record LinhaExcel(int numero, String[] colunas) {
        String texto(int coluna) {
            return Objects.requireNonNullElse(colunas[coluna], "").strip();
        }
    }

    private static final class FormatoExcel extends DataFormatter {
        private final boolean data1904;

        FormatoExcel(boolean data1904) {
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

    private static final class LeitorDeLinhas implements XSSFSheetXMLHandler.SheetContentsHandler {
        private final Folha folha;
        private LinhaExcel linha;
        private boolean cabecalhoLido;

        LeitorDeLinhas(Folha folha) {
            this.folha = folha;
        }

        @Override
        public void startRow(int indice) {
            linha = new LinhaExcel(indice + 1, new String[folha.colunas()]);
        }

        @Override
        public void cell(String referencia, String valor, XSSFComment comentario) {
            int coluna = new CellReference(referencia).getCol();
            if (coluna < folha.colunas()) {
                linha.colunas()[coluna] = valor;
            }
        }

        @Override
        public void endRow(int indice) {
            if (indice == 0) {
                cabecalhoLido = true;
            }
            validarCabecalhoPresente();
            folha.consumir().accept(linha);
        }

        void validarCabecalhoPresente() {
            if (!cabecalhoLido) {
                throw new IllegalArgumentException("Cabeçalho ausente na planilha.");
            }
        }
    }
}
