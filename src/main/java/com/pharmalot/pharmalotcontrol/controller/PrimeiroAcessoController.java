package com.pharmalot.pharmalotcontrol.controller;

import com.pharmalot.pharmalotcontrol.service.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.security.Principal;

@Controller
@RequestMapping("/primeiro-acesso")
public class PrimeiroAcessoController {
    private final UsuarioService usuarios;

    public PrimeiroAcessoController(UsuarioService usuarios) {
        this.usuarios = usuarios;
    }

    @GetMapping
    public String primeiroAcesso(Principal principal) {
        return usuarios.precisaDecidirSenhaInicial(principal.getName()) ? "primeiro-acesso" : "redirect:/";
    }

    @PostMapping("/manter")
    public String manter(Principal principal) {
        usuarios.manterSenhaInicial(principal.getName());
        return "redirect:/";
    }

    @PostMapping("/trocar")
    public String trocar(@RequestParam("atual") String atual, @RequestParam("nova") String nova,
                         @RequestParam("confirmacao") String confirmacao, Authentication sessao,
                         HttpServletRequest request, HttpServletResponse response, RedirectAttributes mensagens) {
        try {
            if (!usuarios.trocarSenhaInicial(sessao.getName(), atual, nova, confirmacao)) {
                return "redirect:/";
            }
        } catch (IllegalArgumentException e) {
            mensagens.addFlashAttribute("erro", e.getMessage());
            return "redirect:/primeiro-acesso";
        }
        new SecurityContextLogoutHandler().logout(request, response, sessao);
        return "redirect:/login?senhaAlterada";
    }
}
