package com.pharmalot.pharmalotcontrol.service;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** OCR local ao servidor, sem serviços externos e sem armazenamento permanente de imagens. */
@Service
public class LeituraFotoOpService {
    private static final Pattern OP = Pattern.compile("(?<![0-9])[0-9]{6}(?![0-9])");
    private final Semaphore execucoes = new Semaphore(1);

    public static List<String> extrairCandidatos(String texto) {
        var encontrados = new LinkedHashSet<String>();
        OP.matcher(texto == null ? "" : texto).results().limit(100)
                .forEach(resultado -> encontrados.add(resultado.group()));
        return List.copyOf(encontrados);
    }

    public List<String> reconhecer(MultipartFile foto) {
        if (foto == null || foto.isEmpty() || foto.getSize() > 3_000_000)
            throw new IllegalArgumentException("Selecione uma foto de até 3 MB.");
        if (!execucoes.tryAcquire())
            throw new IllegalStateException("Outra foto está sendo processada. Aguarde e tente novamente.");

        Path diretorio = null;
        Process processo = null;
        try {
            BufferedImage imagem;
            try (var entrada = foto.getInputStream(); var stream = ImageIO.createImageInputStream(entrada)) {
                if (stream == null) throw new IllegalArgumentException("Foto inválida.");
                var leitores = ImageIO.getImageReaders(stream);
                if (!leitores.hasNext()) throw new IllegalArgumentException("Use uma foto JPEG ou PNG.");
                var leitor = leitores.next();
                try {
                    leitor.setInput(stream, true, true);
                    String formato = leitor.getFormatName();
                    if (!"JPEG".equalsIgnoreCase(formato) && !"PNG".equalsIgnoreCase(formato))
                        throw new IllegalArgumentException("Use uma foto JPEG ou PNG.");
                    int largura = leitor.getWidth(0), altura = leitor.getHeight(0);
                    if (largura < 80 || altura < 80 || largura > 2400 || altura > 2400
                            || (long) largura * altura > 4_000_000)
                        throw new IllegalArgumentException("Foto fora das dimensões permitidas. Tire outra foto.");
                    imagem = leitor.read(0);
                } finally { leitor.dispose(); }
            }
            diretorio = Files.createTempDirectory("opcenter-ocr-");
            Path arquivo = diretorio.resolve("foto.png");
            ImageIO.write(imagem, "png", arquivo.toFile());
            Path baseSaida = diretorio.resolve("resultado");
            String executavel = System.getenv("OPCENTER_TESSERACT");
            if (executavel == null || executavel.isBlank()) executavel = "tesseract";
            var comando = new ProcessBuilder(executavel, arquivo.toString(), baseSaida.toString(),
                    "-l", "eng", "--psm", "11");
            comando.environment().put("OMP_THREAD_LIMIT", "1");
            comando.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            comando.redirectError(ProcessBuilder.Redirect.DISCARD);
            processo = comando.start();
            if (!processo.waitFor(15, TimeUnit.SECONDS)) {
                processo.destroyForcibly();
                throw new IllegalStateException("A leitura demorou demais. Aproxime a câmera do número e tente novamente.");
            }
            Path resultado = diretorio.resolve("resultado.txt");
            if (processo.exitValue() != 0 || !Files.isRegularFile(resultado))
                throw new IllegalStateException("Não foi possível reconhecer o número. Digite a OP manualmente.");
            if (Files.size(resultado) > 100_000)
                throw new IllegalArgumentException("A foto contém texto demais. Fotografe apenas a identificação.");
            return extrairCandidatos(Files.readString(resultado));
        } catch (IOException e) {
            throw new IllegalStateException("Leitura de foto indisponível neste servidor ou foto inválida. Use a busca manual.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Leitura interrompida. Tente novamente.");
        } finally {
            try {
                if (processo != null && processo.isAlive()) processo.destroyForcibly();
                if (diretorio != null) {
                    for (String nome : List.of("foto.png", "resultado.txt")) {
                        try { Files.deleteIfExists(diretorio.resolve(nome)); } catch (IOException ignored) {}
                    }
                    try { Files.deleteIfExists(diretorio); } catch (IOException ignored) {}
                }
            } finally { execucoes.release(); }
        }
    }
}
