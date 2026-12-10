package com.pharmalot.pharmalotcontrol;

import com.pharmalot.pharmalotcontrol.service.AuditoriaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import java.util.Map;

@Configuration
public class AuditoriaNavegacaoConfig implements WebMvcConfigurer {
    private static final Map<String, String> PAGINAS = Map.of(
            "/", "Home", "/producao", "Atualização lotes", "/historico", "Lotes atualizados",
            "/producao/buscar", "Busca de OP ou lote", "/buscar", "Busca de OP antiga",
            "/relatorios", "Indicadores", "/administracao", "Importação Opcenter",
            "/usuarios", "Usuários", "/logbook", "Logbook", "/equipamentos", "Equipamentos");
    private final AuditoriaService auditoria;

    public AuditoriaNavegacaoConfig(AuditoriaService auditoria) {
        this.auditoria = auditoria;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                        Object handler, Exception exception) {
                if (!"GET".equals(request.getMethod()) || exception != null || response.getStatus() >= 300
                        || request.getUserPrincipal() == null) {
                    return;
                }
                String caminho = request.getRequestURI().substring(request.getContextPath().length());
                String pagina = PAGINAS.getOrDefault(caminho, "Logbook");
                String termo = request.getParameter("/producao/buscar".equals(caminho) ? "numeroOp" : "op");
                if (termo != null && ("/producao/buscar".equals(caminho) || "/buscar".equals(caminho))) {
                    pagina += " · " + termo.strip();
                }
                try {
                    auditoria.registrar(request.getUserPrincipal().getName(), "Consulta", pagina);
                } catch (RuntimeException e) {
                    LoggerFactory.getLogger(AuditoriaNavegacaoConfig.class).error("Falha ao registrar consulta", e);
                }
            }
        }).addPathPatterns(PAGINAS.keySet().toArray(String[]::new)).addPathPatterns("/logbook/**");
    }
}
