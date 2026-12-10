package com.pharmalot.pharmalotcontrol.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "usuario_sistema")
public class Usuario {
    @Id
    @Column(length = 64)
    private String login;

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, length = 100)
    private String senhaHash;

    @Column(nullable = false)
    private boolean administrador;

    @Column(name = "primeiro_acesso_concluido_em")
    private Instant primeiroAcessoConcluidoEm;

    protected Usuario() {
    }

    public Usuario(String login, String nome, String senhaHash, boolean administrador) {
        this.login = login;
        this.nome = nome;
        this.senhaHash = senhaHash;
        this.administrador = administrador;
    }

    public String getLogin() { return login; }
    public String getNome() { return nome; }
    public String getSenhaHash() { return senhaHash; }
    public boolean isAdministrador() { return administrador; }

    public boolean isPrimeiroAcessoPendente() {
        return primeiroAcessoConcluidoEm == null;
    }

    public void concluirPrimeiroAcesso() {
        primeiroAcessoConcluidoEm = Instant.now();
    }

    public void trocarSenha(String novoHash) {
        senhaHash = novoHash;
    }
}
