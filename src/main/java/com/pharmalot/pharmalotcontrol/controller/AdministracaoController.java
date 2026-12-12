package com.pharmalot.pharmalotcontrol.controller;

import com.pharmalot.pharmalotcontrol.service.ImportacaoOpcenterService;
import com.pharmalot.pharmalotcontrol.service.ImportacaoInfoTeutoService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.security.Principal;

@Controller
public class AdministracaoController {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AdministracaoController.class);
    private final ImportacaoOpcenterService importacao;

    private final ImportacaoInfoTeutoService infoTeuto;

    public AdministracaoController(ImportacaoOpcenterService importacao, ImportacaoInfoTeutoService infoTeuto) {
        this.importacao = importacao;
        this.infoTeuto = infoTeuto;
    }

    @GetMapping("/administracao")
    public String administracao() {
        return "administracao";
    }

    @PostMapping("/administracao/importar")
    public String importarBase(@RequestParam("periodo") MultipartFile periodo, @RequestParam("etapa") MultipartFile etapa,
                               Principal principal, RedirectAttributes mensagens) {
        try {
            var resultado = importacao.importar(periodo, etapa, principal.getName());
            mensagens.addFlashAttribute("sucesso", "%d OPs por Período e %d registros distintos por Etapa importados."
                    .formatted(resultado.ops(), resultado.etapas()));
        } catch (IOException | IllegalArgumentException e) {
            mensagens.addFlashAttribute("erro", "Não foi possível importar: " + e.getMessage());
        } catch (org.springframework.dao.DataAccessException | org.springframework.transaction.TransactionException e) {
            log.error("Falha ao gravar a importação Opcenter", e);
            mensagens.addFlashAttribute("erro", "Não foi possível gravar as planilhas no banco de dados.");
        }
        return "redirect:/administracao";
    }

    @PostMapping("/administracao/infoteuto")
    public String importarInfoTeuto(@RequestParam("arquivoInfoTeuto") MultipartFile arquivo,
                                    Principal principal, RedirectAttributes mensagens) {
        try {
            var resultado = infoTeuto.importar(arquivo, principal.getName());
            mensagens.addFlashAttribute("sucesso",
                    "InfoTeuto: %d OPs, %d avaliações e %d linhas sem OP, lote ou data. Semanas de implantação importadas: %d."
                            .formatted(resultado.ops(), resultado.avaliacoes(), resultado.ignoradas(),
                                    resultado.semanasImplantacao()));
        } catch (IOException | IllegalArgumentException e) {
            mensagens.addFlashAttribute("erro", "Não foi possível importar o InfoTeuto: " + e.getMessage());
        } catch (org.springframework.dao.DataAccessException | org.springframework.transaction.TransactionException e) {
            log.error("Falha ao gravar a importação InfoTeuto", e);
            mensagens.addFlashAttribute("erro", "Não foi possível gravar a planilha InfoTeuto.");
        }
        return "redirect:/administracao";
    }
}
