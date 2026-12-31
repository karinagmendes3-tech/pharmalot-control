package com.pharmalot.pharmalotcontrol.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.IntStream;

public final class SemanaProjeto {
    public static final LocalDate INICIO = LocalDate.of(2026, 8, 3);

    private SemanaProjeto() {
    }

    public static Integer numero(LocalDate data) {
        if (data == null || data.isBefore(INICIO)) {
            return null;
        }
        return Math.toIntExact(ChronoUnit.WEEKS.between(INICIO, data) + 1);
    }

    public static List<Periodo> periodos() {
        Integer atual = numero(OpcoesProducao.hoje());
        var formato = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        return IntStream.rangeClosed(1, atual == null ? 0 : atual)
                .mapToObj(n -> new Periodo(n, "Semana " + n + " · " + segunda(n).format(formato)
                        + " a " + segunda(n).plusDays(6).format(formato))).toList();
    }

    public record Periodo(int numero, String rotulo) {}

    public static LocalDate segunda(int semana) {
        return INICIO.plusWeeks(semana - 1L);
    }
}
