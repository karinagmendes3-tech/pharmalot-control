package com.pharmalot.pharmalotcontrol.controller;

import com.pharmalot.pharmalotcontrol.repository.OpBaseRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.text.Normalizer;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

@Controller
public class RelatoriosController {

    private final OpBaseRepository opBaseRepository;

    public RelatoriosController(OpBaseRepository opBaseRepository) {
        this.opBaseRepository = opBaseRepository;
    }

    @GetMapping("/relatorios")
    public String relatorios(Model model) {
        var ordens = opBaseRepository.findAll();
        var lotes = new HashSet<String>();
        var porMes = new TreeMap<YearMonth, Integer>();
        int concluidas = 0;
        int abandonadas = 0;
        int emAndamento = 0;
        int outros = 0;

        for (var ordem : ordens) {
            switch (normalizar(ordem.getStatusOp())) {
                case "concluido", "concluida", "finalizado", "finalizada", "completed", "complete" -> concluidas++;
                case "abandonado", "abandonada", "aborted", "abandoned" -> abandonadas++;
                case "em andamento", "em execucao", "in progress", "running", "executing" -> emAndamento++;
                default -> outros++;
            }

            var lote = ordem.getLote();
            if (lote != null && !lote.isBlank()) {
                lotes.add(lote.strip().toUpperCase(Locale.ROOT));
            }
            if (ordem.getDataHoraCriacao() != null) {
                porMes.merge(YearMonth.from(ordem.getDataHoraCriacao()), 1, Integer::sum);
            }
        }

        var formato = DateTimeFormatter.ofPattern("MM/yyyy");
        var meses = porMes.entrySet().stream()
                .map(mes -> new Barra(mes.getKey().format(formato), mes.getValue()))
                .toList();

        model.addAttribute("totalOps", ordens.size());
        model.addAttribute("totalLotes", lotes.size());
        model.addAttribute("status", List.of(
                new Barra("Concluídas", concluidas),
                new Barra("Abandonadas", abandonadas),
                new Barra("Em andamento", emAndamento),
                new Barra("Outros ou sem status", outros)
        ));
        model.addAttribute("meses", meses);
        model.addAttribute("maximoMensal", porMes.values().stream()
                .mapToInt(Integer::intValue).max().orElse(1));
        return "relatorios";
    }

    private static String normalizar(String status) {
        if (status == null) {
            return "";
        }
        return Normalizer.normalize(status, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .strip()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    public record Barra(String rotulo, int quantidade) {
    }
}