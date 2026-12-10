package com.pharmalot.pharmalotcontrol.controller;

import com.pharmalot.pharmalotcontrol.repository.EventoAuditoriaRepository;
import com.pharmalot.pharmalotcontrol.repository.UsuarioRepository;
import com.pharmalot.pharmalotcontrol.service.UsuarioService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.security.Principal;
import java.time.ZoneId;

@Controller
@RequestMapping("/usuarios")
public class UsuariosController {
    private final UsuarioRepository usuarios;
    private final EventoAuditoriaRepository eventos;
    private final UsuarioService servico;

    public UsuariosController(UsuarioRepository usuarios, EventoAuditoriaRepository eventos,
                              UsuarioService servico) {
        this.usuarios = usuarios;
        this.eventos = eventos;
        this.servico = servico;
    }

    @GetMapping
    public String usuarios(@RequestParam(name = "usuario", defaultValue = "") String filtro,
                           @RequestParam(name = "pagina", defaultValue = "0") int pagina, Model model) {
        String usuario = UsuarioService.normalizar(filtro);
        var pedido = PageRequest.of(Math.max(pagina, 0), 50);
        model.addAttribute("contas", usuarios.findAllByOrderByLoginAsc());
        model.addAttribute("filtro", usuario);
        model.addAttribute("eventos", usuario.isEmpty() ? eventos.findAllByOrderByIdDesc(pedido)
                : eventos.findByUsuarioOrderByIdDesc(usuario, pedido));
        model.addAttribute("zonaAuditoria", ZoneId.of("America/Sao_Paulo"));
        return "usuarios";
    }

    @PostMapping
    public String criar(@RequestParam("login") String login, @RequestParam("nome") String nome,
                        @RequestParam("senha") String senha, Principal principal, RedirectAttributes mensagens) {
        try {
            servico.criar(login, nome, senha, principal.getName());
            mensagens.addFlashAttribute("sucesso", "Usuário criado.");
        } catch (IllegalArgumentException e) {
            mensagens.addFlashAttribute("erro", e.getMessage());
        } catch (DataIntegrityViolationException e) {
            mensagens.addFlashAttribute("erro", "Não foi possível criar a conta. Verifique se o usuário já existe.");
        }
        return "redirect:/usuarios";
    }
}
