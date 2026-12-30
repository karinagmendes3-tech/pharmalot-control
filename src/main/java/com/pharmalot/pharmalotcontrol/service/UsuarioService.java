package com.pharmalot.pharmalotcontrol.service;

import com.pharmalot.pharmalotcontrol.model.Usuario;
import com.pharmalot.pharmalotcontrol.model.UsuarioAutenticado;
import com.pharmalot.pharmalotcontrol.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;

@Service
public class UsuarioService implements UserDetailsService {
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final EntityManager entidades;
    private final AuditoriaService auditoria;

    public UsuarioService(UsuarioRepository usuarios, PasswordEncoder encoder,
                          EntityManager entidades, AuditoriaService auditoria) {
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.entidades = entidades;
        this.auditoria = auditoria;
    }

    @Override
    public UserDetails loadUserByUsername(String login) {
        Usuario usuario = usuarios.findById(normalizar(login))
                .filter(conta -> !conta.isExcluido())
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado."));
        return new UsuarioAutenticado(usuario);
    }

    @Transactional
    public void criar(String login, String nome, String senha, String administrador) {
        String identificador = normalizar(login);
        String nomeLimpo = nome.strip();
        if (!identificador.matches("[a-z0-9][a-z0-9._-]{2,63}")) {
            throw new IllegalArgumentException("Use de 3 a 64 caracteres no usuário: letras, números, ponto, hífen ou sublinhado.");
        }
        if (nomeLimpo.isBlank() || nomeLimpo.length() > 120) {
            throw new IllegalArgumentException("Informe um nome de até 120 caracteres.");
        }
        if ("admin".equals(identificador) || usuarios.existsById(identificador)) {
            throw new IllegalArgumentException("Já existe uma conta com esse usuário.");
        }
        validarSenha(senha);
        // INSERT explícito preserva a conta existente se dois cadastros ocorrerem ao mesmo tempo.
        entidades.persist(new Usuario(identificador, nomeLimpo, encoder.encode(senha), false));
        auditoria.registrar(administrador, "Usuário criado", identificador);
    }

    @Transactional
    public void configurarAdministrador(String senha) {
        if (!usuarios.existsById("admin") && !senha.isBlank()) {
            validarSenha(senha);
            entidades.persist(new Usuario("admin", "Administrador", encoder.encode(senha), true));
        }
    }

    @Transactional(readOnly = true)
    public boolean sessaoValida(UsuarioAutenticado sessao) {
        return usuarios.findById(sessao.getUsername())
                .filter(conta -> !conta.isExcluido())
                .map(conta -> Objects.equals(conta.getRevisaoSenha(), sessao.getRevisaoSenha()))
                .orElse(false);
    }

    @Transactional
    public void definirSupervisor(String login, boolean supervisor, String administrador) {
        Usuario conta = contaGerenciavel(login);
        conta.definirSupervisor(supervisor);
        auditoria.registrar(administrador, "Perfil alterado", conta.getLogin() + (supervisor ? " · Supervisor" : " · Usuário"));
    }

    @Transactional
    public void redefinirSenha(String login, String senha, String confirmacao, String administrador) {
        Usuario conta = contaGerenciavel(login);
        validarSenha(senha);
        if (!senha.equals(confirmacao)) {
            throw new IllegalArgumentException("A senha e a confirmação precisam ser iguais.");
        }
        if (encoder.matches(senha, conta.getSenhaHash())) {
            throw new IllegalArgumentException("Escolha uma senha temporária diferente da atual.");
        }
        conta.redefinirSenha(encoder.encode(senha));
        auditoria.registrar(administrador, "Senha redefinida", conta.getLogin());
    }

    @Transactional
    public void excluir(String login, String administrador) {
        Usuario conta = contaGerenciavel(login);
        conta.excluir();
        auditoria.registrar(administrador, "Usuário excluído", conta.getLogin());
    }

    private Usuario contaGerenciavel(String login) {
        Usuario conta = bloquearConta(login);
        if (conta.isAdministrador() || conta.isExcluido()) {
            throw new IllegalArgumentException("Esta conta não está disponível para essa ação.");
        }
        return conta;
    }

    @Transactional(readOnly = true)
    public boolean precisaDecidirSenhaInicial(String login) {
        return usuarios.findById(normalizar(login))
                .map(Usuario::isPrimeiroAcessoPendente)
                .orElse(false);
    }

    @Transactional
    public void manterSenhaInicial(String login) {
        Usuario conta = bloquearConta(login);
        if (!conta.isExcluido() && conta.isPrimeiroAcessoPendente()) {
            conta.concluirPrimeiroAcesso();
            auditoria.registrar(conta.getLogin(), "Senha inicial mantida", "");
        }
    }

    @Transactional
    public boolean trocarSenhaInicial(String login, String atual, String nova, String confirmacao) {
        Usuario conta = bloquearConta(login);
        if (conta.isExcluido() || !conta.isPrimeiroAcessoPendente()) {
            return false;
        }
        if (atual.getBytes(StandardCharsets.UTF_8).length > 72 || !encoder.matches(atual, conta.getSenhaHash())) {
            throw new IllegalArgumentException("A senha atual está incorreta.");
        }
        validarSenha(nova);
        if (!nova.equals(confirmacao)) {
            throw new IllegalArgumentException("A nova senha e a confirmação precisam ser iguais.");
        }
        if (nova.equals(atual)) {
            throw new IllegalArgumentException("Escolha uma senha diferente da inicial.");
        }
        conta.trocarSenha(encoder.encode(nova));
        conta.concluirPrimeiroAcesso();
        auditoria.registrar(conta.getLogin(), "Senha inicial alterada", "");
        return true;
    }

    private Usuario bloquearConta(String login) {
        Usuario conta = entidades.find(Usuario.class, normalizar(login), LockModeType.PESSIMISTIC_WRITE);
        if (conta == null) {
            throw new UsernameNotFoundException("Usuário não encontrado.");
        }
        return conta;
    }

    private static void validarSenha(String senha) {
        if (senha.isBlank() || senha.length() < 12 || senha.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("A senha deve ter pelo menos 12 caracteres e no máximo 72 bytes em UTF-8.");
        }
    }

    public static String normalizar(String login) {
        return login.strip().toLowerCase(Locale.ROOT);
    }
}
