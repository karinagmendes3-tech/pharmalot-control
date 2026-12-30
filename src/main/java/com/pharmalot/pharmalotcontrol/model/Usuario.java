package com.pharmalot.pharmalotcontrol.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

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

    // Nullable para preservar compatibilidade com contas cadastradas anteriormente.
    @Column(name = "supervisor")
    private Boolean supervisor;

    @Column(name = "primeiro_acesso_concluido_em")
    private Instant primeiroAcessoConcluidoEm;

    @Column(name = "excluido_em")
    private Instant excluidoEm;

    @Column(name = "revisao_senha", length = 36)
    private String revisaoSenha;

    protected Usuario() {
    }

    public Usuario(String login, String nome, String senhaHash, boolean administrador) {
        this.login = login;
        this.nome = nome;
        trocarSenha(senhaHash);
        this.administrador = administrador;
    }

    public String getLogin() { return login; }
    public String getNome() { return nome; }
    public String getSenhaHash() { return senhaHash; }
    public boolean isSupervisor() { return Boolean.TRUE.equals(supervisor); }
    public void definirSupervisor(boolean valor) {
        supervisor = valor;
        revisaoSenha = UUID.randomUUID().toString();
    }
    public boolean isAdministrador() { return administrador; }

    public boolean isPrimeiroAcessoPendente() {
        return primeiroAcessoConcluidoEm == null;
    }

    public void concluirPrimeiroAcesso() {
        primeiroAcessoConcluidoEm = Instant.now();
    }

    public void trocarSenha(String novoHash) {
        senhaHash = novoHash;
        revisaoSenha = UUID.randomUUID().toString();
    }

    public void redefinirSenha(String novoHash) {
        trocarSenha(novoHash);
        primeiroAcessoConcluidoEm = null;
    }

    public boolean isExcluido() {
        return excluidoEm != null;
    }

    public String getRevisaoSenha() {
        return revisaoSenha;
    }

    public void excluir() {
        excluidoEm = Instant.now();
        trocarSenha("!");
    }
}
