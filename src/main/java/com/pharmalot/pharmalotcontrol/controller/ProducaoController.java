package com.pharmalot.pharmalotcontrol.controller;

import com.pharmalot.pharmalotcontrol.model.OrdemProducao;
import com.pharmalot.pharmalotcontrol.service.ProducaoService;
import com.pharmalot.pharmalotcontrol.service.OpBaseService;
import com.pharmalot.pharmalotcontrol.repository.OpcenterEtapaRepository;
import com.pharmalot.pharmalotcontrol.repository.ProducaoInfoTeutoRepository;
import com.pharmalot.pharmalotcontrol.model.SemanaProjeto;
import org.springframework.format.annotation.DateTimeFormat;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Optional;

@Controller
public class ProducaoController {

    private final ProducaoService producaoService;

    private final OpBaseService opBaseService;
    private final OpcenterEtapaRepository etapasOpcenter;
    private final ProducaoInfoTeutoRepository infoTeuto;

    public ProducaoController(ProducaoService producaoService, OpBaseService opBaseService,
                              OpcenterEtapaRepository etapasOpcenter, ProducaoInfoTeutoRepository infoTeuto) {
        this.producaoService = producaoService;
        this.opBaseService = opBaseService;
        this.etapasOpcenter = etapasOpcenter;
        this.infoTeuto = infoTeuto;
    }

    private void adicionarDadosOpcenter(String op, Model model) {
        opBaseService.buscarPorOp(op).ifPresent(base -> model.addAttribute("baseOpcenter", base));
        model.addAttribute("etapasOpcenter", etapasOpcenter.findByNumeroOpIgnoreCaseOrderByEtapaAsc(op));
        LocalDate dataReal = producaoService.buscarUltimaDataProducao(op);
        model.addAttribute("dataProducao", dataReal);
        model.addAttribute("semanaProjeto", SemanaProjeto.numero(dataReal));
        model.addAttribute("inicioProjeto", SemanaProjeto.INICIO);
    }


    /* =====================================
       TELA DE PRODUÇÃO
    ===================================== */

    @GetMapping("/producao")
    public String producao() {

        return "producao";
    }


    /* =====================================
       BUSCAR OP
    ===================================== */

    @GetMapping("/producao/buscar")
    public String buscarOp(
            @RequestParam String numeroOp,
            @RequestParam(defaultValue = "op") String tipoBusca,
            Model model) {

        String op = numeroOp.trim();
        if (op.isBlank()) {
            model.addAttribute("registroErro", "Informe o número da OP ou do lote.");
            return "producao";
        }
        model.addAttribute("tipoBusca", tipoBusca);
        model.addAttribute("termoBusca", op);
        if ("lote".equals(tipoBusca)) {
            var resultados = new LinkedHashMap<String, OrdemDoLote>();
            opBaseService.buscarPorLote(op).forEach(ordem -> resultados.put(ordem.getOp(),
                    new OrdemDoLote(ordem.getOp(), ordem.getDescricaoProduto(), ordem.getStatusOp())));
            infoTeuto.findByLoteIgnoreCaseOrderByNumeroOpAsc(op).forEach(ordem -> resultados.putIfAbsent(
                    ordem.getNumeroOp(), new OrdemDoLote(ordem.getNumeroOp(), ordem.getDescricaoProduto(), "InfoTeuto")));
            model.addAttribute("opsDoLote", resultados.values());
            return "producao";
        }
        adicionarDadosOpcenter(op, model);

        Optional<OrdemProducao> ordem =
                producaoService.buscarPorOp(op);

        if (ordem.isPresent()) {

            model.addAttribute(
                    "ordem",
                    ordem.get()
            );

            model.addAttribute(
                    "encontrada",
                    true
            );

        } else {

            OrdemProducao novaOrdem =
                    new OrdemProducao();

            novaOrdem.setNumeroOp(op);

            model.addAttribute(
                    "ordem",
                    novaOrdem
            );

            model.addAttribute(
                    "encontrada",
                    false
            );
        }

        return "producao";
    }


    /* =====================================
       SALVAR REGISTRO DE PRODUÇÃO
    ===================================== */

    @PostMapping("/producao/salvar")
    public String salvarRegistro(

            @RequestParam String numeroOp,

            @RequestParam(required = false)
            String codigoProduto,

            @RequestParam(required = false)
            String descricaoProduto,

            @RequestParam(required = false)
            String lote,

            @RequestParam(required = false)
            String statusOp,

            @RequestParam String etapa,

            @RequestParam String statusProcesso,

            @RequestParam(defaultValue = "0")
            Integer quantidadeDesvios,

            @RequestParam(required = false)
            String observacao,

            @RequestParam(name = "dataProducao", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataProducao,

            Principal principal, Model model) {


        /* =====================================
           BUSCA A OP
        ===================================== */

        String op = numeroOp.trim();
        if (op.isBlank()) {
            model.addAttribute("registroErro", "Informe o número da OP ou do lote.");
            return "producao";
        }

        Optional<OrdemProducao> existente =
                producaoService.buscarPorOp(op);

        OrdemProducao ordem;


        /* =====================================
           OP JÁ EXISTENTE
        ===================================== */

        if (existente.isPresent()) {

            ordem = existente.get();

        }


        /* =====================================
           NOVA OP
        ===================================== */

        else {

            ordem = new OrdemProducao();

            ordem.setNumeroOp(op);

            ordem.setOrigemDados("MANUAL");
        }


        /* =====================================
           ATUALIZA OS DADOS DA OP
        ===================================== */

        ordem.setCodigoProduto(codigoProduto);

        ordem.setDescricaoProduto(
                descricaoProduto
        );

        ordem.setLote(lote);

        ordem.setStatusOp(statusOp);


        /* =====================================
           DATA DE CRIAÇÃO
        ===================================== */

        if (ordem.getDataCriacao() == null) {

            ordem.setDataCriacao(
                    LocalDateTime.now()
            );
        }


        /* =====================================
           SALVA OU ATUALIZA A OP
        ===================================== */

        OrdemProducao ordemSalva = producaoService.salvarAtualizacao(
                ordem, etapa, statusProcesso, quantidadeDesvios, principal.getName(), observacao, dataProducao);

        /* =====================================
           RETORNA PARA A TELA
        ===================================== */

        model.addAttribute(
                "ordem",
                ordemSalva
        );

        model.addAttribute(
                "encontrada",
                true
        );

        model.addAttribute(
                "sucesso",
                "Registro salvo com sucesso."
        );


        adicionarDadosOpcenter(ordemSalva.getNumeroOp(), model);
        return "producao";
    }
    public record OrdemDoLote(String op, String descricaoProduto, String statusOp) {}
}
