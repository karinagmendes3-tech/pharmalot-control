package com.pharmalot.pharmalotcontrol.service;

import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.IIOImage;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

/** Validação no servidor e normalização do JPEG, sem preservar metadados da câmera. */
public final class EvidenciaImagem {
    public static final int MAX_BYTES = 800_000;
    private static final int MAX_DIMENSAO = 1800;

    private EvidenciaImagem() {}

    public static byte[] preparar(String base64, String status) {
        if (base64 == null || base64.isEmpty()) return null;
        if (!"Interrompido".equals(status))
            throw new IllegalArgumentException("A foto do erro só pode ser anexada a um processo interrompido.");
        if (base64.length() > ((MAX_BYTES + 2) / 3) * 4)
            throw new IllegalArgumentException("Foto muito grande. Anexe outra imagem.");
        try {
            byte[] dados = Base64.getDecoder().decode(base64);
            if (dados.length == 0 || dados.length > MAX_BYTES)
                throw new IllegalArgumentException("Tamanho da foto inválido.");
            try (var entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(dados))) {
                var leitores = ImageIO.getImageReaders(entrada);
                if (!leitores.hasNext()) throw new IOException("Formato inválido");
                var leitor = leitores.next();
                BufferedImage original;
                try {
                    if (!"JPEG".equalsIgnoreCase(leitor.getFormatName())) throw new IOException("Formato inválido");
                    leitor.setInput(entrada, true, true);
                    int largura = leitor.getWidth(0), altura = leitor.getHeight(0);
                    if (largura < 1 || altura < 1 || largura > MAX_DIMENSAO || altura > MAX_DIMENSAO)
                        throw new IOException("Dimensões inválidas");
                    original = leitor.read(0);
                } finally { leitor.dispose(); }
                // Recria a imagem sem metadados nem conteúdo anexado ao arquivo original.
                var rgb = new BufferedImage(original.getWidth(), original.getHeight(), BufferedImage.TYPE_INT_RGB);
                var g = rgb.createGraphics();
                try {
                    g.setColor(Color.WHITE);
                    g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
                    g.drawImage(original, 0, 0, null);
                } finally { g.dispose(); }
                for (float qualidade : new float[]{.88f, .76f, .60f}) {
                    var resultado = new ByteArrayOutputStream();
                    var escritor = ImageIO.getImageWritersByFormatName("JPEG").next();
                    try (var saida = ImageIO.createImageOutputStream(resultado)) {
                        escritor.setOutput(saida);
                        var config = escritor.getDefaultWriteParam();
                        config.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                        config.setCompressionQuality(qualidade);
                        escritor.write(null, new IIOImage(rgb, null, null), config);
                    } finally { escritor.dispose(); }
                    if (resultado.size() <= MAX_BYTES) return resultado.toByteArray();
                }
                throw new IOException("Foto muito grande");
            }
        } catch (IOException | RuntimeException e) {
            throw new IllegalArgumentException("Foto inválida ou muito grande. Anexe outra imagem.");
        }
    }
}
