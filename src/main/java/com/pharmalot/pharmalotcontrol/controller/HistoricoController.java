package com.pharmalot.pharmalotcontrol.controller;

import com.pharmalot.pharmalotcontrol.model.HistoricoProducao;
import com.pharmalot.pharmalotcontrol.model.OpcoesProducao;
import com.pharmalot.pharmalotcontrol.model.SemanaProjeto;
import jakarta.servlet.http.HttpServletRequest;
import com.pharmalot.pharmalotcontrol.service.ProducaoService;

import org.springframework.stereotype.Controller;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataAccessException;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.ui.Model;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.List;

@Controller
public class HistoricoController {

    private final ProducaoService producaoService;

    public HistoricoController(ProducaoService producaoService) {
        this.producaoService = producaoService;
    }


    /* =====================================
       EXIBIR HISTÓRICO
    ===================================== */

    @GetMapping("/historico")
    public String historico(Model model, HttpServletRequest request) {

        List<HistoricoProducao> registros =
                producaoService.buscarTodoHistorico();

        model.addAttribute(
                "registros",
                registros
        );

        model.addAttribute("registrosComRevisoes", producaoService.registrosComRevisoes());
        model.addAttribute("motivos", OpcoesProducao.MOTIVOS);
        model.addAttribute("hoje", OpcoesProducao.hoje());
        model.addAttribute("registrosComEvidencia", producaoService.registrosComEvidencia());
        model.addAttribute("etapas", OpcoesProducao.ETAPAS);
        model.addAttribute("semanasFiltro", SemanaProjeto.periodos());
        model.addAttribute("statusProcessos", OpcoesProducao.STATUS);
        model.addAttribute("podeValidar", request.isUserInRole("ADMIN") || request.isUserInRole("SUPERVISOR"));
        return "historico";
    }


    // A mesma autenticação do histórico protege a leitura da imagem.
    @GetMapping("/historico/foto/{id}")
    public ResponseEntity<byte[]> foto(@PathVariable Long id) {
        return producaoService.buscarEvidencia(id)
                .map(imagem -> ResponseEntity.ok()
                        .contentType(MediaType.IMAGE_JPEG)
                        .cacheControl(CacheControl.noStore())
                        .header("X-Content-Type-Options", "nosniff")
                        .header("Content-Disposition", "inline; filename=\"evidencia.jpg\"")
                        .body(imagem))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/historico/editar")
    public ResponseEntity<Map<String, String>> corrigir(@RequestParam Long historicoId,
            @RequestParam String tokenEdicao,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataAtualizacao,
            @RequestParam(defaultValue = "") String etapa, @RequestParam(defaultValue = "") String statusProcesso,
            @RequestParam(defaultValue = "") String motivoInterrupcao,
            @RequestParam(defaultValue = "") String observacao, Principal principal) {
        try {
            boolean alterado = producaoService.corrigirHistorico(historicoId, tokenEdicao, dataAtualizacao,
                    etapa, statusProcesso, motivoInterrupcao, observacao, principal.getName());
            return ResponseEntity.ok(Map.of("mensagem", alterado ? "Alterações salvas com sucesso." : "Nenhuma alteração para salvar."));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(409).body(Map.of("mensagem", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("mensagem", e.getMessage()));
        } catch (DataAccessException e) {
            return ResponseEntity.status(503).body(Map.of("mensagem", "Não foi possível salvar. Tente novamente."));
        }
    }

    @GetMapping("/historico/revisoes/{id}")
    public ResponseEntity<List<ProducaoService.RevisaoExibicao>> revisoes(@PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(producaoService.buscarRevisoes(id));
    }

    @PostMapping("/historico/validar")
    public String validar(@RequestParam Long historicoId, @RequestParam String tokenEdicao, Principal principal, RedirectAttributes mensagens) {
        try {
            producaoService.validarRegistro(historicoId, principal.getName(), tokenEdicao);
            mensagens.addFlashAttribute("sucesso", "Status validado com sucesso.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            mensagens.addFlashAttribute("erro", e.getMessage());
        }
        return "redirect:/historico";
    }

    /* =====================================
       SALVAR JUSTIFICATIVA DO SUPERVISOR
    ===================================== */

    @PostMapping("/historico/justificar")
    public String salvarJustificativa(
            @RequestParam Long historicoId,
            @RequestParam String justificativa,
            Principal principal,
            RedirectAttributes redirectAttributes) {

        /*
         * Evita justificativa vazia.
         */
        if (justificativa == null || justificativa.isBlank() || justificativa.strip().length() > 2000) {

            redirectAttributes.addFlashAttribute(
                    "erro",
                    "Informe uma justificativa de até 2.000 caracteres."
            );

            return "redirect:/historico";
        }


        try {

            producaoService.salvarJustificativaSupervisor(
                    historicoId,
                    justificativa.trim(),
                    principal.getName()
            );

            redirectAttributes.addFlashAttribute(
                    "sucesso",
                    "Justificativa do supervisor salva com sucesso."
            );

        } catch (Exception e) {

            redirectAttributes.addFlashAttribute(
                    "erro",
                    e.getMessage()
            );
        }

        return "redirect:/historico";
    }
}