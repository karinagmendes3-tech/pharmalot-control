package com.pharmalot.pharmalotcontrol;

import com.pharmalot.pharmalotcontrol.model.UsuarioAutenticado;
import com.pharmalot.pharmalotcontrol.service.UsuarioService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

final class ValidadorSessao extends OncePerRequestFilter {
    private final UsuarioService usuarios;
    private final SecurityContextLogoutHandler sair = new SecurityContextLogoutHandler();

    ValidadorSessao(UsuarioService usuarios) {
        this.usuarios = usuarios;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String caminho = request.getServletPath();
        return caminho.startsWith("/css/") || caminho.startsWith("/images/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws IOException, ServletException {
        var sessao = SecurityContextHolder.getContext().getAuthentication();
        if (sessao != null && sessao.isAuthenticated() && !(sessao instanceof AnonymousAuthenticationToken)
                && (!(sessao.getPrincipal() instanceof UsuarioAutenticado usuario) || !usuarios.sessaoValida(usuario))) {
            sair.logout(request, response, sessao);
            response.sendRedirect(request.getContextPath() + "/login?sessaoEncerrada");
            return;
        }
        chain.doFilter(request, response);
    }
}
