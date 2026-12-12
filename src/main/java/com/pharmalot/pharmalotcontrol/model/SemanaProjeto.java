package com.pharmalot.pharmalotcontrol.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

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

    public static LocalDate segunda(int semana) {
        return INICIO.plusWeeks(semana - 1L);
    }
}
