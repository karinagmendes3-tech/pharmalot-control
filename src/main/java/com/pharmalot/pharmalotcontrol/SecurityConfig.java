package com.pharmalot.pharmalotcontrol;

import com.pharmalot.pharmalotcontrol.service.AuditoriaService;
import com.pharmalot.pharmalotcontrol.service.UsuarioService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.logout.SimpleUrlLogoutSuccessHandler;

@Configuration
public class SecurityConfig {
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public ApplicationRunner administradorInicial(UsuarioService usuarios,
                                                   @Value("${PHARMALOT_ADMIN_PASSWORD:}") String senhaInicial) {
        return args -> usuarios.configurarAdministrador(senhaInicial);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, AuditoriaService auditoria,
                                                   UsuarioService usuarios) throws Exception {
        var entrada = new SimpleUrlAuthenticationSuccessHandler("/");
        var primeiroAcesso = new SimpleUrlAuthenticationSuccessHandler("/primeiro-acesso");
        var saida = new SimpleUrlLogoutSuccessHandler();
        saida.setDefaultTargetUrl("/login?logout");

        http.addFilterBefore(new ValidadorSessao(usuarios), AuthorizationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/css/**", "/images/**").permitAll()
                        .requestMatchers("/usuarios", "/usuarios/**").hasRole("ADMIN")
                        .requestMatchers("/historico/validar", "/historico/justificar").hasAnyRole("ADMIN", "SUPERVISOR")
                        .anyRequest().authenticated())
                .formLogin(form -> form.loginPage("/login")
                        .successHandler((request, response, authentication) -> {
                            auditoria.registrar(authentication.getName(), "Login", "");
                            var destino = usuarios.precisaDecidirSenhaInicial(authentication.getName())
                                    ? primeiroAcesso : entrada;
                            destino.onAuthenticationSuccess(request, response, authentication);
                        })
                        .permitAll())
                .logout(logout -> logout.logoutSuccessHandler((request, response, authentication) -> {
                    if (authentication != null) {
                        auditoria.registrar(authentication.getName(), "Logout", "");
                    }
                    saida.onLogoutSuccess(request, response, authentication);
                }).permitAll());
        return http.build();
    }
}
