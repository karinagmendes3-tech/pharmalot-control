package com.pharmalot.pharmalotcontrol.controller;

import com.pharmalot.pharmalotcontrol.model.*;
import com.pharmalot.pharmalotcontrol.service.ProducaoService;
import org.springframework.dao.DataAccessException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.security.Principal;
import java.time.LocalDate;

@Controller
public class ProducaoController {
    private final ProducaoService producaoService;
    public ProducaoController(ProducaoService producaoService) { this.producaoService = producaoService; }

    @ModelAttribute
    public void opcoes(Model model) {
        model.addAttribute("etapas", OpcoesProducao.ETAPAS);
        model.addAttribute("statusProcessos", OpcoesProducao.STATUS);
        model.addAttribute("statusOrdens", OpcoesProducao.STATUS_OP);
        model.addAttribute("motivos", OpcoesProducao.MOTIVOS);
        model.addAttribute("hoje", OpcoesProducao.hoje());
    }

    @GetMapping("/producao")
    public String producao(Model model) {
        if (!model.containsAttribute("ordem")) model.addAttribute("ordem", new OrdemProducao());
        return "producao";
    }

    @GetMapping("/producao/buscar")
    public String buscarOp(@RequestParam String numeroOp,
            @RequestParam(defaultValue = "op") String tipoBusca, Model model) {
        String termo = numeroOp.strip();
        model.addAttribute("tipoBusca", tipoBusca);
        model.addAttribute("termoBusca", termo);
        if (termo.isBlank() || termo.length() > 255) {
            model.addAttribute("registroErro", "Informe um número de OP ou lote válido.");
            return producao(model);
        }
        if ("lote".equals(tipoBusca)) {
            var resultados = producaoService.buscarPorLote(termo);
            if (resultados.size() == 1) {
                preencher(resultados.getFirst(), true, model);
            } else if (resultados.isEmpty()) {
                var nova = new OrdemProducao();
                nova.setLote(termo);
                preencher(nova, false, model);
            } else {
                model.addAttribute("opsDoLote", resultados);
                model.addAttribute("aguardandoSelecao", true);
                return producao(model);
            }
        } else {
            if (termo.length() > 64) {
                model.addAttribute("registroErro", "Número de OP deve ter até 64 caracteres.");
                return producao(model);
            }
            var ordem = producaoService.buscarPorOp(termo);
            var nova = new OrdemProducao();
            nova.setNumeroOp(termo);
            preencher(ordem.orElse(nova), ordem.isPresent(), model);
        }
        return "producao";
    }

    private void preencher(OrdemProducao ordem, boolean encontrada, Model model) {
        model.addAttribute("ordem", ordem);
        model.addAttribute("encontrada", encontrada);
        model.addAttribute("statusOpSelecionado", OpcoesProducao.opcao(OpcoesProducao.STATUS_OP, ordem.getStatusOp()));
        model.addAttribute("desviosImportados", encontrada ? producaoService.desviosImportados(ordem.getNumeroOp()) : null);
    }

    @PostMapping("/producao/salvar")
    public String salvarRegistro(@RequestParam String numeroOp,
            @RequestParam(defaultValue = "") String codigoProduto,
            @RequestParam(defaultValue = "") String descricaoProduto,
            @RequestParam(defaultValue = "") String lote,
            @RequestParam String statusOp, @RequestParam String etapa, @RequestParam String statusProcesso,
            @RequestParam(defaultValue = "") String motivoInterrupcao,
            @RequestParam(defaultValue = "") String observacao,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataAtualizacao,
            Principal principal, Model model, RedirectAttributes mensagem) {
        try {
            var salva = producaoService.salvarAtualizacao(numeroOp, codigoProduto, descricaoProduto, lote,
                    statusOp, etapa, statusProcesso, motivoInterrupcao, principal.getName(), observacao, dataAtualizacao);
            mensagem.addFlashAttribute("sucesso", "Registro salvo com sucesso.");
            mensagem.addAttribute("numeroOp", salva.getNumeroOp());
            return "redirect:/producao/buscar";
        } catch (IllegalArgumentException | DataAccessException e) {
            model.addAttribute("registroErro", e instanceof IllegalArgumentException ? e.getMessage()
                    : "Não foi possível salvar. Verifique se a OP já foi cadastrada e tente novamente.");
            var existente = producaoService.buscarPorOp(numeroOp);
            var nova = new OrdemProducao();
            nova.setNumeroOp(numeroOp); nova.setCodigoProduto(codigoProduto);
            nova.setDescricaoProduto(descricaoProduto); nova.setLote(lote);
            nova.setStatusOp(statusOp);
            preencher(existente.orElse(nova), existente.isPresent(), model);
            model.addAttribute("statusOpSelecionado", statusOp);
            model.addAttribute("etapaSelecionada", etapa);
            model.addAttribute("statusSelecionado", statusProcesso);
            model.addAttribute("motivoSelecionado", motivoInterrupcao);
            model.addAttribute("observacao", observacao);
            model.addAttribute("dataSelecionada", dataAtualizacao);
            return "producao";
        }
    }
}
