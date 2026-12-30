package com.pharmalot.pharmalotcontrol.model;

import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;

public final class UsuarioAutenticado extends User {
    private final String nome;
    private final String revisaoSenha;

    public UsuarioAutenticado(Usuario usuario) {
        super(usuario.getLogin(), usuario.getSenhaHash(),
                AuthorityUtils.createAuthorityList(usuario.isAdministrador() ? "ROLE_ADMIN" : (usuario.isSupervisor() ? "ROLE_SUPERVISOR" : "ROLE_USUARIO")));
        this.nome = usuario.getNome();
        this.revisaoSenha = usuario.getRevisaoSenha();
    }

    public String getNome() {
        return nome;
    }

    public String getRevisaoSenha() {
        return revisaoSenha;
    }
}
