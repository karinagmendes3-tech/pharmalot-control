package com.pharmalot.pharmalotcontrol.service;

import com.pharmalot.pharmalotcontrol.model.EventoAuditoria;
import com.pharmalot.pharmalotcontrol.repository.EventoAuditoriaRepository;
import org.springframework.stereotype.Service;

@Service
public class AuditoriaService {
    private final EventoAuditoriaRepository eventos;

    public AuditoriaService(EventoAuditoriaRepository eventos) {
        this.eventos = eventos;
    }

    public void registrar(String usuario, String acao, String referencia) {
        // Limita por pontos de código para não quebrar caracteres Unicode no truncamento.
        int tamanho = referencia.codePointCount(0, referencia.length());
        String alvo = referencia.substring(0, referencia.offsetByCodePoints(0, Math.min(tamanho, 255)));
        eventos.save(new EventoAuditoria(usuario, acao, alvo));
    }
}
