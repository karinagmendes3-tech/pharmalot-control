package com.pharmalot.pharmalotcontrol.model;

import java.time.*;
import java.util.List;

public final class OpcoesProducao {
    private OpcoesProducao() {}
    public static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    public static final List<String> ETAPAS = List.of("Pesagem", "Manipulação", "Compressão",
            "Encapsulamento", "Revestimento", "Flexografia", "Acondicionamento", "Envase");
    public static final List<String> STATUS = List.of("Em andamento", "Concluído", "Interrompido");
    public static final List<String> STATUS_OP = List.of("Fechado", "Reconciliado", "Cancelado",
            "Produção em andamento", "Produção finalizada", "Criado", "Preparação finalizada",
            "Lançado", "Preparação em andamento", "Pronto para prd");
    public static final List<String> MOTIVOS = List.of("OP NÃO INICIADA", "PROCESSO NÃO FINALIZADO",
            "FALTA DE LANÇAMENTO DA OP", "SEMIACABADO NÃO FINALIZADO", "TROCA DE SEMIACABADO",
            "PESADO NO SGP", "ROTEIRO ANTIGO", "ERRO NO SISTEMA", "NÃO APARECEU NO FLOWMGT");
    public static LocalDate hoje() { return LocalDate.now(BRASILIA); }
    public static LocalDateTime agora() { return LocalDateTime.now(BRASILIA); }
    public static String opcao(List<String> opcoes, String valor) {
        return valor == null ? "" : opcoes.stream().filter(v -> v.equalsIgnoreCase(valor.strip())).findFirst().orElse("");
    }
    public static String exigir(List<String> opcoes, String valor, String mensagem) {
        String normalizado = opcao(opcoes, valor);
        if (normalizado.isEmpty()) throw new IllegalArgumentException(mensagem);
        return normalizado;
    }
}
